(() => {
    if (window.jalasiriBridgeInitialized) {
        if (window.jalasiriEmitNow) window.jalasiriEmitNow();
        return;
    }
    window.jalasiriBridgeInitialized = true;

    const used = new Set();
    const hasBridge = () => !!(window.JalasiriBridge && typeof window.JalasiriBridge.onState === 'function');
    const normalize = value => (value || '').trim().toLowerCase().replace(/\s+/g, ' ');
    const cleanText = value => (value || '').replace(/\s+/g, ' ').trim();
    const visible = node => {
        if (!node) return false;
        if (node.getClientRects().length === 0) return false;
        const style = getComputedStyle(node);
        return style.visibility !== 'hidden' && style.display !== 'none' && parseFloat(style.opacity || '1') > 0;
    };
    const labels = node => [node.textContent, node.getAttribute('value'), node.getAttribute('aria-label')]
        .map(normalize);

    function emit(payload) {
        if (!hasBridge()) return;
        try {
            window.JalasiriBridge.onState(JSON.stringify(payload));
        } catch (ignored) {}
    }

    function clickOnce(key, matcher, controls) {
        if (used.has(key)) return false;
        const matches = controls.filter(node => labels(node).some(matcher));
        if (matches.length !== 1) return false;
        used.add(key);
        const target = matches[0];
        // Redirect cross-origin target="my-iframe" forms to top-level so WebView tracks GPMWEBNEW directly.
        if (target.form && target.form.target === 'my-iframe') {
            target.form.target = '_self';
        }
        target.click();
        return true;
    }

    function getLoginModal() {
        return document.getElementById('myModal') || null;
    }

    function modalEl(id) {
        const modal = getLoginModal();
        if (modal) {
            const inside = modal.querySelector('#' + id);
            if (inside) return inside;
        }
        return document.getElementById(id);
    }

    let captchaSyncStarted = false;
    let captchaSynced = false;
    let captchaLoading = false;
    let captchaSeq = 0;

    function syncLiveCaptcha(force) {
        const img = modalEl('img1');
        if (!img) return;
        if (!force && captchaSyncStarted) return;
        captchaSyncStarted = true;
        captchaSynced = false;
        captchaLoading = true;
        captchaSeq++;
        const seq = captchaSeq;
        const finishSync = ok => {
            if (seq !== captchaSeq) return;
            captchaLoading = false;
            captchaSynced = !!ok;
            scheduleEmit(20);
        };
        img.onload = () => finishSync(img.naturalWidth > 0 && img.naturalHeight > 0);
        img.onerror = () => finishSync(false);
        const btn = document.querySelector('#myModal button.fa-refresh, #myModal button[onclick*="refreshcaptcha" i], #myModal a[onclick*="refreshcaptcha" i]');
        if (force && btn) {
            btn.click();
        } else {
            img.src = 'CaptchaServlet?t=' + Date.now() + '_' + seq;
        }
        setTimeout(() => {
            if (seq === captchaSeq && captchaLoading) {
                finishSync(img.complete && img.naturalWidth > 0);
            }
        }, 12000);
        scheduleEmit(10);
    }

    function getCaptchaDataUrl(img) {
        if (!img || !img.complete || img.naturalWidth === 0 || img.naturalHeight === 0) return '';
        try {
            const canvas = document.createElement('canvas');
            canvas.width = img.naturalWidth;
            canvas.height = img.naturalHeight;
            const ctx = canvas.getContext('2d');
            ctx.fillStyle = '#ffffff';
            ctx.fillRect(0, 0, canvas.width, canvas.height);
            ctx.drawImage(img, 0, 0);
            return canvas.toDataURL('image/png');
        } catch (e) {
            return '';
        }
    }

    function watchCaptchaImage(img) {
        if (!img || img.jalasiriWatched) return;
        img.jalasiriWatched = true;
        img.addEventListener('load', () => {
            if (captchaLoading && img.naturalWidth > 0) {
                captchaLoading = false;
                captchaSynced = true;
            }
            scheduleEmit(40);
        });
        img.addEventListener('error', () => {
            if (captchaLoading) {
                captchaLoading = false;
                captchaSynced = false;
            }
            scheduleEmit(120);
        });
    }

    function findErrorText(container) {
        if (!container) return '';
        const candidates = [...container.querySelectorAll(
            '.alert, .alert-danger, .error, .err, .text-danger, [role=alert], span[style*="red"], p[style*="red"], div[style*="red"], font[color*="red"]'
        )].filter(visible);
        for (const el of candidates) {
            const text = cleanText(el.textContent);
            if (text.length > 0 && text.length < 300) return text;
        }
        return '';
    }

    function findVisibleControls() {
        return [...document.querySelectorAll('a, button, input[type=button], input[type=submit], [role=button]')]
            .filter(visible);
    }

    function resolveLabel(el) {
        if (!el) return '';
        if (el.id) {
            const explicit = document.querySelector(`label[for="${CSS.escape ? CSS.escape(el.id) : el.id}"]`);
            if (explicit) {
                const t = cleanText(explicit.textContent);
                if (t) return t;
            }
        }
        const parentLabel = el.closest('label');
        if (parentLabel) {
            const clone = parentLabel.cloneNode(true);
            clone.querySelectorAll('input, select, textarea').forEach(n => n.remove());
            const t = cleanText(clone.textContent);
            if (t) return t;
        }
        const tr = el.closest('tr');
        if (tr) {
            const cells = [...tr.querySelectorAll('th, td')];
            if (cells.length >= 2 && !cells[0].contains(el)) {
                const t = cleanText(cells[0].textContent);
                if (t && t.length <= 220) return t;
            }
        }
        let prev = el.previousElementSibling;
        for (let i = 0; i < 3 && prev; i++) {
            const t = cleanText(prev.textContent);
            if (t && t.length <= 160 && !prev.querySelector('input, select, textarea')) return t;
            prev = prev.previousElementSibling;
        }
        const pPrev = el.parentElement && el.parentElement.previousElementSibling;
        if (pPrev && !pPrev.querySelector('input, select, textarea')) {
            const t = cleanText(pPrev.textContent);
            if (t && t.length <= 160) return t;
        }
        return cleanText(el.getAttribute('aria-label') || el.getAttribute('placeholder') || el.title || el.name || el.id || 'Field');
    }

    function isMandatoryControl(el, labelText) {
        if (!el) return false;
        if (el.required || el.getAttribute('aria-required') === 'true') return true;
        return /\*/.test(labelText || '');
    }

    function elementKey(el) {
        return el.id || el.name || '';
    }

    function findElementByKey(key) {
        if (!key) return null;
        return document.getElementById(key) || document.getElementsByName(key)[0] || null;
    }

    function extractStatusMessage(root) {
        if (!root) return '';
        const selectors = [
            '.alert-success', '.alert-danger', '.alert-warning', '.alert',
            '.spt-msg', '.spt-status', '.spt-error', '.text-success', '.text-danger',
            '[id*="lblMsg"]', '[id*="lblMessage"]', '[id*="lblStatus"]', '[id*="lblError"]',
            '[role=alert]'
        ];
        const msgs = [];
        for (const sel of selectors) {
            for (const el of root.querySelectorAll(sel)) {
                if (!visible(el)) continue;
                const text = cleanText(el.textContent);
                if (text && !msgs.includes(text) && text.length < 400) msgs.push(text);
            }
        }
        return msgs.join(' ');
    }

    function findProgressSubmitButton(page) {
        const known = document.getElementById('ContentPlaceHolder1_btnSubmit');
        if (known && visible(known)) return known;
        const candidates = [...page.querySelectorAll('input[type=submit], button[type=submit], input[type=button], button')]
            .filter(visible);
        return candidates.find(b => /\b(submit|save|update)\b/i.test(cleanText(b.value || b.textContent))) || known || null;
    }

    function findWorkTypeSelect() {
        const known = document.getElementById('ContentPlaceHolder1_ddlWorkType');
        if (known) return known;
        if (!/soakpitprogress/i.test(location.pathname)) return null;
        return [...document.querySelectorAll('select')].find(visible) || null;
    }

    function detectProgressEntry() {
        const ddl = findWorkTypeSelect();
        if (!ddl) return null;
        const page = document.querySelector('main.spt-page')
            || document.getElementById('ContentPlaceHolder1_pnlMain')
            || ddl.closest('form')
            || document.body;
        const h1 = page.querySelector('h1');
        const metaEl = page.querySelector('.spt-meta');
        const workTypes = [...ddl.options].map(opt => ({
            value: opt.value || '',
            label: cleanText(opt.textContent)
        }));
        const selectedWorkType = ddl.value || '';

        const sections = [...page.querySelectorAll('.spt-section')];
        let sectionTitle = '';
        if (sections.length >= 2) {
            const head = sections[1].querySelector('.spt-section__head');
            if (head) sectionTitle = cleanText(head.textContent);
        }

        const captured = new Set([ddl]);
        let target = '';
        const fields = [];
        const extraFields = [];
        const extraCheckboxes = [];

        const table = page.querySelector('.spt-progress-table') || page.querySelector('table');
        if (table) {
            for (const row of table.querySelectorAll('tr')) {
                const cells = [...row.querySelectorAll('th, td')];
                if (cells.length < 2) continue;
                const labelText = cleanText(cells[0].textContent);
                const control = cells[cells.length - 1].querySelector('input:not([type=hidden]):not([type=submit]):not([type=button]), select, textarea');
                if (!control) {
                    if (/^target$/i.test(labelText)) {
                        target = cleanText(cells[cells.length - 1].textContent);
                    }
                    continue;
                }
                captured.add(control);
                const key = elementKey(control);
                const tag = control.tagName.toLowerCase();
                const type = (control.type || 'text').toLowerCase();
                const readOnly = !!control.readOnly || !!control.disabled || control.classList.contains('spt-backend');

                if (tag === 'input' && (type === 'text' || type === 'number' || type === 'tel')) {
                    const numeric = control.inputMode === 'numeric' || type === 'number' || control.classList.contains('spt-num');
                    fields.push({
                        key,
                        id: control.id || '',
                        name: control.name || '',
                        kind: 'input',
                        inputType: numeric ? 'number' : type,
                        label: labelText,
                        value: control.value || '',
                        placeholder: control.placeholder || '',
                        readOnly,
                        mandatory: isMandatoryControl(control, labelText),
                        maxLength: control.maxLength > 0 ? control.maxLength : 6,
                        group: readOnly ? 'backend' : 'editable'
                    });
                } else if (tag === 'select') {
                    extraFields.push({
                        key,
                        id: control.id || '',
                        name: control.name || '',
                        kind: 'select',
                        label: labelText,
                        value: control.value || '',
                        options: [...control.options].map(o => ({ value: o.value || '', label: cleanText(o.textContent) })),
                        readOnly: !!control.disabled,
                        mandatory: isMandatoryControl(control, labelText),
                        hasPostBack: /__doPostBack/i.test(control.getAttribute('onchange') || '')
                    });
                } else if (tag === 'input' && type === 'checkbox') {
                    extraCheckboxes.push({
                        key,
                        id: control.id || '',
                        name: control.name || '',
                        label: labelText || resolveLabel(control),
                        checked: !!control.checked,
                        disabled: !!control.disabled,
                        mandatory: isMandatoryControl(control, labelText)
                    });
                } else {
                    extraFields.push({
                        key,
                        id: control.id || '',
                        name: control.name || '',
                        kind: tag === 'textarea' ? 'textarea' : 'input',
                        inputType: type,
                        label: labelText,
                        value: control.value || '',
                        placeholder: control.placeholder || '',
                        readOnly,
                        mandatory: isMandatoryControl(control, labelText),
                        maxLength: control.maxLength > 0 ? control.maxLength : 200
                    });
                }
            }
        }

        const chk = document.getElementById('ContentPlaceHolder1_chkDeclaration');
        if (chk) captured.add(chk);
        let declarationText = '';
        if (chk) {
            declarationText = resolveLabel(chk);
        }

        const btn = findProgressSubmitButton(page);
        if (btn) captured.add(btn);

        // Dynamic portal-change scanner: capture ANY new visible input/select/checkbox/radio/textarea added to the page.
        const radioGroups = new Map();
        const allControls = [...page.querySelectorAll('input, select, textarea')].filter(visible);
        for (const el of allControls) {
            if (captured.has(el)) continue;
            const tag = el.tagName.toLowerCase();
            const type = (el.type || 'text').toLowerCase();
            if (tag === 'input' && (type === 'hidden' || type === 'submit' || type === 'button' || type === 'reset' || type === 'image')) {
                continue;
            }
            const key = elementKey(el);
            if (!key) continue;
            captured.add(el);
            const labelText = resolveLabel(el);

            if (tag === 'input' && type === 'checkbox') {
                extraCheckboxes.push({
                    key,
                    id: el.id || '',
                    name: el.name || '',
                    label: labelText,
                    checked: !!el.checked,
                    disabled: !!el.disabled,
                    mandatory: isMandatoryControl(el, labelText)
                });
            } else if (tag === 'input' && type === 'radio') {
                const groupKey = el.name || key;
                if (!radioGroups.has(groupKey)) {
                    radioGroups.set(groupKey, {
                        key: groupKey,
                        name: groupKey,
                        kind: 'radio',
                        label: cleanText((el.closest('fieldset, .form-group, tr') && el.closest('fieldset, .form-group, tr').querySelector('legend, .spt-label, th, td:first-child') || {}).textContent) || groupKey,
                        options: []
                    });
                }
                radioGroups.get(groupKey).options.push({
                    id: el.id || '',
                    value: el.value || '',
                    label: labelText,
                    checked: !!el.checked,
                    disabled: !!el.disabled
                });
            } else if (tag === 'select') {
                extraFields.push({
                    key,
                    id: el.id || '',
                    name: el.name || '',
                    kind: 'select',
                    label: labelText,
                    value: el.value || '',
                    options: [...el.options].map(o => ({ value: o.value || '', label: cleanText(o.textContent) })),
                    readOnly: !!el.disabled,
                    mandatory: isMandatoryControl(el, labelText),
                    hasPostBack: /__doPostBack/i.test(el.getAttribute('onchange') || '')
                });
            } else if (tag === 'textarea') {
                extraFields.push({
                    key,
                    id: el.id || '',
                    name: el.name || '',
                    kind: 'textarea',
                    label: labelText,
                    value: el.value || '',
                    placeholder: el.placeholder || '',
                    readOnly: !!el.readOnly || !!el.disabled,
                    mandatory: isMandatoryControl(el, labelText),
                    maxLength: el.maxLength > 0 ? el.maxLength : 500
                });
            } else {
                const numeric = el.inputMode === 'numeric' || type === 'number' || type === 'tel';
                extraFields.push({
                    key,
                    id: el.id || '',
                    name: el.name || '',
                    kind: 'input',
                    inputType: numeric ? 'number' : type,
                    label: labelText,
                    value: el.value || '',
                    placeholder: el.placeholder || '',
                    readOnly: !!el.readOnly || !!el.disabled,
                    mandatory: isMandatoryControl(el, labelText),
                    maxLength: el.maxLength > 0 ? el.maxLength : 120
                });
            }
        }
        for (const group of radioGroups.values()) {
            extraFields.push(group);
        }

        let helperNote = '';
        let lastSubmitted = '';
        for (const el of page.querySelectorAll('p, div, span, small')) {
            if (el.children.length > 0 || !visible(el)) continue;
            const text = cleanText(el.textContent);
            if (!text) continue;
            if (/^last submitted on/i.test(text)) {
                lastSubmitted = text;
            } else if (/updated from backend|mandatory on submit|only vo buildings grounded/i.test(text)) {
                helperNote = text;
            }
        }

        return {
            screen: 'progress_entry',
            heading: h1 ? cleanText(h1.textContent) : 'Jalasiri Progress Entry',
            meta: metaEl ? cleanText(metaEl.textContent) : '',
            workTypes,
            selectedWorkType,
            sectionTitle,
            target,
            fields,
            extraFields,
            extraCheckboxes,
            helperNote,
            lastSubmitted,
            hasDeclaration: !!chk,
            declarationText,
            declarationChecked: chk ? !!chk.checked : false,
            submitLabel: btn ? (cleanText(btn.value || btn.textContent) || 'Submit') : 'Submit',
            submitEnabled: btn ? !btn.disabled : false,
            statusMessage: extractStatusMessage(page),
            url: location.href
        };
    }

    function detectVisiblePopup() {
        const selectors = [
            '.swal2-popup', '.sweet-alert', '.modal.show .modal-content',
            '.modal[style*="display: block"] .modal-content',
            '.modal[style*="display:block"] .modal-content',
            '[role="dialog"]', 'dialog[open]', '.toast.show'
        ];
        for (const sel of selectors) {
            for (const el of document.querySelectorAll(sel)) {
                if (!visible(el)) continue;
                // Ignore the login modal itself (#myModal)
                if (el.id === 'myModal' || el.closest('#myModal')) continue;
                if (el.querySelector('#npwd, #userId, #otp, #cp')) continue;
                const titleEl = el.querySelector('.modal-title, .swal2-title, h1, h2, h3, h4, h5, strong');
                const bodyEl = el.querySelector('.modal-body, .swal2-html-container, .toast-body, p');
                const title = titleEl ? cleanText(titleEl.textContent) : 'Portal Message';
                const message = bodyEl ? cleanText(bodyEl.textContent) : cleanText(el.textContent);
                if (!message || message.length > 500) continue;
                return {
                    title: title || 'Portal Message',
                    message,
                    hasOk: !!el.querySelector('button, input[type=button], input[type=submit], .btn-close, [data-bs-dismiss]')
                };
            }
        }
        return null;
    }

    function detectOtpScreen() {
        const inputs = [...document.querySelectorAll('input')].filter(visible)
            .filter(node => node.type !== 'hidden' && node.type !== 'submit' && node.type !== 'button' && node.type !== 'password');
        // Exclude username (#userId) and captcha (#cp) inputs explicitly because Telangana ePanchayat keeps them visible when OTP appears!
        const candidateInputs = inputs.filter(node => node.id !== 'userId' && node.id !== 'cp');
        const directOtp = document.getElementById('otp');
        let otpInputs = [];
        if (directOtp && visible(directOtp)) {
            otpInputs = [directOtp];
        } else {
            otpInputs = candidateInputs.filter(node =>
                node.autocomplete === 'one-time-code'
                || /\botp\b|otp/i.test([node.name, node.id, node.placeholder, node.getAttribute('aria-label')].join(' '))
            );
        }
        if (otpInputs.length === 0) {
            // Also detect if #submit1 was hidden by the server's OTP script and a new input exists
            const submit1 = document.getElementById('submit1');
            if (submit1 && !visible(submit1) && candidateInputs.length > 0) {
                otpInputs = [candidateInputs[0]];
            } else {
                return null;
            }
        }

        const primary = otpInputs[0];
        const container = primary.closest('#myModal, [role=dialog], dialog, .modal-content, form') || document.body;
        const pvals = document.getElementById('pvals');
        const pvalsText = pvals && visible(pvals) ? cleanText(pvals.textContent) : '';
        const controls = findVisibleControls().filter(c => container.contains(c) || c.closest('form') === primary.closest('form'));
        const resendBtn = controls.find(c => /resend/i.test(labels(c).join(' ')));
        let maxLen = 6;
        if (otpInputs.length === 1 && primary.maxLength > 0 && primary.maxLength <= 10) {
            maxLen = primary.maxLength;
        } else if (otpInputs.length > 1) {
            maxLen = otpInputs.length;
        }
        const err = pvalsText && /invalid|expired|wrong|fail|error|valid for/i.test(pvalsText)
            ? pvalsText
            : findErrorText(container);
        return {
            screen: 'otp',
            message: pvalsText && !err ? pvalsText : 'Enter the OTP sent to your registered mobile number.',
            error: err,
            maxLength: maxLen,
            resendAvailable: !!resendBtn,
            url: location.href
        };
    }

    function countUnexpectedLoginControls(container, known) {
        const els = [...container.querySelectorAll('input, select, textarea')].filter(visible);
        return els.filter(el => {
            if (known.has(el)) return false;
            const t = (el.type || 'text').toLowerCase();
            return t !== 'hidden' && t !== 'submit' && t !== 'button' && t !== 'reset';
        }).length;
    }

    function detectDeptLogin() {
        const pwd = modalEl('npwd');
        const user = modalEl('userId');
        const cp = modalEl('cp');
        const img = modalEl('img1');
        if (!pwd || !user || !cp || !visible(pwd)) return null;
        if (img) {
            watchCaptchaImage(img);
            // Fix official /cs race: onload_captcha() requests img1 then img2, so img2 overwrites the session captcha.
            // Wait until the page finishes loading, then refresh ONLY #img1 once so the displayed image matches the session.
            if (!captchaSyncStarted) {
                if (document.readyState === 'complete') {
                    setTimeout(() => syncLiveCaptcha(false), 350);
                } else {
                    window.addEventListener('load', () => setTimeout(() => syncLiveCaptcha(false), 350), { once: true });
                    // Safety fallback if load event is delayed
                    setTimeout(() => { if (!captchaSyncStarted) syncLiveCaptcha(false); }, 1800);
                }
            }
        }
        const modal = getLoginModal() || pwd.closest('form') || document.body;
        const unexpected = countUnexpectedLoginControls(modal, new Set([user, pwd, cp]));
        const pvals = modalEl('pvals');
        const pv = pvals && visible(pvals) ? cleanText(pvals.textContent) : '';
        return {
            screen: 'dept_login',
            username: user.value || '',
            captchaDataUrl: captchaSynced ? getCaptchaDataUrl(img) : '',
            captchaLoading: !captchaSynced && (captchaLoading || !captchaSyncStarted),
            captchaSeq,
            captchaSynced,
            error: pv || findErrorText(modal),
            hasExtraControls: unexpected > 0,
            url: location.href
        };
    }

    function detectGpmLogin() {
        const isGpm = /tgprepanchayat\.telangana\.gov\.in/i.test(location.hostname);
        const inputs = [...document.querySelectorAll('input')].filter(visible);
        const pwd = inputs.find(n => n.type === 'password');
        if (!pwd) return null;
        if (!isGpm && !/gpmwebnew/i.test(location.pathname)) return null;
        const container = pwd.closest('form, .card, .login-card') || document.body;
        const user = inputs.find(n => n !== pwd && (n.type === 'text' || n.type === 'email'
            || /user|name|id/i.test([n.name, n.id, n.placeholder].join(' '))));
        const known = new Set([pwd]);
        if (user) known.add(user);
        const unexpected = countUnexpectedLoginControls(container, known);
        return {
            screen: 'gpm_login',
            username: user ? (user.value || '') : '',
            error: findErrorText(container),
            hasExtraControls: unexpected > 0,
            url: location.href
        };
    }

    function detectGenericPasswordLogin() {
        const inputs = [...document.querySelectorAll('input')].filter(visible);
        const pwd = inputs.find(n => n.type === 'password');
        if (!pwd) return null;
        const container = pwd.closest('#myModal, [role=dialog], dialog, .modal-content, form') || document.body;
        const img = container.querySelector('img[src*="Captcha" i], img[id*="captcha" i], #img1');
        const user = inputs.find(n => n !== pwd && (n.type === 'text' || n.type === 'email'));
        if (img) {
            watchCaptchaImage(img);
            return {
                screen: 'dept_login',
                username: user ? (user.value || '') : '',
                captchaDataUrl: getCaptchaDataUrl(img),
                error: findErrorText(container),
                hasExtraControls: false,
                url: location.href
            };
        }
        return {
            screen: 'gpm_login',
            username: user ? (user.value || '') : '',
            error: findErrorText(container),
            hasExtraControls: false,
            url: location.href
        };
    }

    function advance() {
        const progress = window.epanchayatLoginOnly ? null : detectProgressEntry();
        if (progress) {
            progress.popup = detectVisiblePopup();
            emit(progress);
            return;
        }

        // CRITICAL: Check OTP BEFORE dept_login because Telangana ePanchayat keeps #userId/#npwd/#cp visible alongside #otp!
        const otp = detectOtpScreen();
        if (otp) {
            emit(otp);
            return;
        }

        const deptLogin = detectDeptLogin();
        if (deptLogin) {
            emit(deptLogin);
            return;
        }

        if (window.epanchayatLoginOnly) {
            const controls = findVisibleControls();
            const signedIn = location.origin === 'https://epanchayat.telangana.gov.in'
                && (/^\/(ihome|deptLoginVerified|login)\/?$/i.test(location.pathname)
                    || document.querySelector('iframe[name="my-iframe"]'))
                && controls.some(el => labels(el).some(name =>
                    ['logout', 'view profile', 'gp monitoring new', 'house tax new', 'epmis'].includes(name)));
            if (signedIn) {
                const modules = [];
                const profileItems = [];
                const seen = new Set();
                [...document.querySelectorAll('form')].forEach((form, idx) => {
                    const btn = form.querySelector('input[type=submit], input[type=Submit], button[type=submit], button, input[type=button]');
                    const label = btn ? cleanText(btn.value || btn.textContent || btn.getAttribute('aria-label') || btn.title) : '';
                    const action = form.getAttribute('action') || '';
                    if (!label) return;
                    const norm = normalize(label);
                    let absAction = '';
                    try { absAction = action ? new URL(action, location.href).href : ''; } catch (e) {}
                    if (norm === 'view profile' || norm === 'change password' || norm === 'logout') {
                        if (!seen.has('p:' + norm)) {
                            seen.add('p:' + norm);
                            profileItems.push({ label, formIndex: idx, action: absAction, isLogout: norm === 'logout' });
                        }
                        return;
                    }
                    if (norm === 'gram panchayat' || norm === 'mandal praja parishad' || norm === 'zilla praja parishad'
                        || norm === 'generate otp to login' || norm === 'login' || norm === 'verify otp') return;
                    if (/^\d{4}-\d{4}$/.test(norm) && /grantdoc/i.test(action)) {
                        if (!seen.has('grant:' + norm)) {
                            seen.add('grant:' + norm);
                            modules.push({ label: cleanText(form.querySelector('legend, h1, h2, h3, h4, .card-title')?.textContent || '') || label, badge: label, key: 'grant_releases', formIndex: idx, action: absAction, needsSecondLogin: false });
                        }
                        return;
                    }
                    if (seen.has(norm)) return;
                    seen.add(norm);
                    const needsSecondLogin = /epdept|epexpenditure|gpmwebnew/i.test(absAction)
                        || norm === 'house tax new' || norm === 'egramswaraj' || norm === 'gp monitoring new';
                    const badge = needsSecondLogin ? '2nd Login' : (norm === 'epmis' ? '18 Reports' : (norm === 'support' ? 'Tickets' : 'Direct'));
                    modules.push({ label, badge, key: norm.replace(/[^a-z0-9]+/g, '_'), formIndex: idx, action: absAction, needsSecondLogin });
                });
                let officeInfo = '';
                const candidates = [...document.querySelectorAll('div, span, td, p')]
                    .filter(el => el.children.length <= 2 && visible(el))
                    .map(el => cleanText(el.textContent))
                    .filter(t => /gram panchayat|mandal|district/i.test(t) && t.length > 8 && t.length < 150);
                if (candidates.length > 0) {
                    officeInfo = candidates[0].replace(/User Name\s*:\s*\S+/i, '').replace(/\|\s*\|/g, '|').trim();
                }
                emit({
                    screen: 'hub_ready',
                    url: location.href,
                    hubPayload: JSON.stringify({ screen: 'hub_home', officeInfo, modules, profileItems, url: location.href })
                });
            } else {
                if (clickOnce('login', v => v === 'department login', controls)) scheduleEmit(350);
                emit({ screen: 'connecting', step: 'opening_login', label: 'Connecting to Telangana ePanchayat...' });
            }
            return;
        }

        const gpmLogin = detectGpmLogin();
        if (gpmLogin) {
            emit(gpmLogin);
            return;
        }

        const genericPwd = detectGenericPasswordLogin();
        if (genericPwd) {
            emit(genericPwd);
            return;
        }

        const controls = findVisibleControls();
        const isGpmHost = /tgprepanchayat\.telangana\.gov\.in/i.test(location.hostname);

        if (isGpmHost) {
            const workSection = value => /^monit[oe]ring of water conservation works under vbgramg/.test(value);
            const allLinks = [...document.querySelectorAll('a, button, [role=button]')];
            const progressLink = allLinks.find(n => labels(n).some(v => v === 'progress entry'));
            const workGroupAll = allLinks.find(n => labels(n).some(workSection));

            if (progressLink && visible(progressLink) && clickOnce('progress-entry', v => v === 'progress entry', controls)) {
                emit({ screen: 'connecting', step: 'opening_progress', label: 'Opening Progress Entry...' });
                return;
            }

            if (workGroupAll && !visible(workGroupAll)) {
                const toggle = document.querySelector('.toggle-sidebar-btn.ep-toggle-mobile, [aria-label="Toggle navigation menu"]');
                if (toggle && !used.has('sidebar-toggle')) {
                    used.add('sidebar-toggle');
                    toggle.click();
                    emit({ screen: 'connecting', step: 'opening_menu', label: 'Opening GP Monitoring menu...' });
                    scheduleEmit(250);
                    return;
                }
            }

            const visibleWorkGroups = controls.filter(node => labels(node).some(workSection));
            if (visibleWorkGroups.length === 1) {
                const group = visibleWorkGroups[0];
                if (group.getAttribute('aria-expanded') !== 'true'
                    && clickOnce('water-conservation', workSection, [group])) {
                    emit({ screen: 'connecting', step: 'opening_menu', label: 'Opening Water Conservation Works...' });
                    scheduleEmit(300);
                    return;
                }
            }

            if (progressLink && clickOnce('progress-entry-direct', v => v === 'progress entry', [progressLink])) {
                emit({ screen: 'connecting', step: 'opening_progress', label: 'Opening Progress Entry...' });
                return;
            }

            emit({ screen: 'connecting', step: 'opening_menu', label: 'Loading GP Monitoring portal...' });
            return;
        }

        if (clickOnce('monitoring', value => value === 'gp monitoring new' || value === 'new gp monitoring', controls)) {
            emit({ screen: 'connecting', step: 'opening_gpm', label: 'Opening GP Monitoring New...' });
            return;
        }

        if (clickOnce('login', value => value === 'department login', controls)) {
            emit({ screen: 'connecting', step: 'opening_login', label: 'Opening Department Login...' });
            scheduleEmit(350);
            return;
        }

        if (/deptloginverified/i.test(location.pathname)) {
            emit({ screen: 'connecting', step: 'opening_gpm', label: 'Connecting to GP Monitoring New...' });
        } else {
            emit({ screen: 'connecting', step: 'opening_login', label: 'Connecting to Telangana ePanchayat...' });
        }
    }

    function dispatchInputEvents(el) {
        el.dispatchEvent(new Event('input', { bubbles: true }));
        el.dispatchEvent(new Event('change', { bubbles: true }));
    }

    window.jalasiriActions = {
        refreshCaptcha() {
            syncLiveCaptcha(true);
        },

        submitDeptLogin(user, pass, captcha) {
            const modal = getLoginModal() || document;
            const userEl = modalEl('userId')
                || [...modal.querySelectorAll('input[type=text]')].find(visible);
            const passEl = modalEl('npwd')
                || [...modal.querySelectorAll('input[type=password]')].find(visible);
            const capEl = modalEl('cp')
                || [...modal.querySelectorAll('input')].filter(visible)
                    .find(n => /captcha|cp/i.test([n.id, n.name, n.placeholder].join(' ')));
            if (!userEl || !passEl) return false;
            userEl.value = user || '';
            dispatchInputEvents(userEl);
            passEl.value = pass || '';
            dispatchInputEvents(passEl);
            if (capEl) {
                capEl.value = captcha || '';
                dispatchInputEvents(capEl);
            }
            const submit = modalEl('submit1')
                || (passEl.form && passEl.form.querySelector('input[type=submit], button[type=submit]'));
            if (submit) {
                submit.click();
                scheduleEmit(600);
                return true;
            }
            return false;
        },

        submitOtp(otp) {
            const code = String(otp || '').trim();
            const directOtp = document.getElementById('otp');
            let targets = [];
            if (directOtp && visible(directOtp)) {
                targets = [directOtp];
            } else {
                const inputs = [...document.querySelectorAll('input')].filter(visible)
                    .filter(n => n.type !== 'hidden' && n.type !== 'submit' && n.type !== 'button'
                        && n.type !== 'password' && n.id !== 'userId' && n.id !== 'cp');
                const otpInputs = inputs.filter(n =>
                    n.autocomplete === 'one-time-code'
                    || /otp/i.test([n.name, n.id, n.placeholder, n.getAttribute('aria-label')].join(' '))
                );
                targets = otpInputs.length > 0 ? otpInputs : inputs;
            }
            if (targets.length === 0) return false;
            if (targets.length > 1 && targets.length === code.length) {
                targets.forEach((el, idx) => {
                    el.value = code.charAt(idx);
                    dispatchInputEvents(el);
                });
            } else {
                targets[0].value = code;
                dispatchInputEvents(targets[0]);
            }
            const container = targets[0].closest('#myModal, [role=dialog], dialog, .modal-content, form') || document.body;
            const controls = findVisibleControls().filter(c => container.contains(c) && c.id !== 'submit1');
            const submit = controls.find(c => /verify|submit|login|continue|validate/i.test(labels(c).join(' ')))
                || [...container.querySelectorAll('input[type=submit], button[type=submit]')]
                    .find(b => visible(b) && b.id !== 'submit1');
            if (submit) {
                submit.click();
                scheduleEmit(700);
                return true;
            }
            const form = targets[0].closest('form');
            if (form) {
                form.submit();
                scheduleEmit(700);
                return true;
            }
            return false;
        },

        dismissPopup() {
            const selectors = [
                '.swal2-confirm', '.sweet-alert button.confirm',
                '.modal.show button[data-bs-dismiss]', '.modal.show .btn-primary',
                '.modal.show .btn-close', '.modal[style*="display: block"] button'
            ];
            for (const sel of selectors) {
                const btn = [...document.querySelectorAll(sel)].find(visible);
                if (btn) { btn.click(); scheduleEmit(150); return true; }
            }
            return false;
        },

        resendOtp() {
            const btn = findVisibleControls().find(c => /resend/i.test(labels(c).join(' ')));
            if (btn) {
                btn.click();
                scheduleEmit(500);
                return true;
            }
            return false;
        },

        submitGpmLogin(pass) {
            const passEl = [...document.querySelectorAll('input[type=password]')].find(visible);
            if (!passEl) return false;
            passEl.value = pass || '';
            dispatchInputEvents(passEl);
            const container = passEl.closest('form') || document.body;
            const controls = findVisibleControls().filter(c => container.contains(c));
            const submit = controls.find(c => /continue|sign in|login|submit/i.test(labels(c).join(' ')))
                || container.querySelector('input[type=submit], button[type=submit], button');
            if (submit) {
                submit.click();
                scheduleEmit(700);
                return true;
            }
            return false;
        },

        selectWorkType(value) {
            const ddl = findWorkTypeSelect();
            if (!ddl) return false;
            ddl.value = value || '';
            if (typeof window.__doPostBack === 'function') {
                window.__doPostBack(ddl.name || 'ctl00$ContentPlaceHolder1$ddlWorkType', '');
            } else {
                dispatchInputEvents(ddl);
                if (typeof ddl.onchange === 'function') ddl.onchange();
            }
            return true;
        },

        setFieldValue(key, value) {
            const el = findElementByKey(key);
            if (!el || el.readOnly || el.disabled) return false;
            el.value = value == null ? '' : String(value);
            dispatchInputEvents(el);
            return true;
        },

        setSelectValue(key, value) {
            const el = findElementByKey(key);
            if (!el || el.disabled) return false;
            el.value = value == null ? '' : String(value);
            if (/__doPostBack/i.test(el.getAttribute('onchange') || '') && typeof window.__doPostBack === 'function') {
                window.__doPostBack(el.name || key, '');
            } else {
                dispatchInputEvents(el);
                if (typeof el.onchange === 'function') el.onchange();
            }
            scheduleEmit(150);
            return true;
        },

        setRadioValue(groupName, value) {
            const radios = [...document.getElementsByName(groupName)];
            const target = radios.find(r => (r.value || '') === String(value) || r.id === String(value));
            if (!target || target.disabled) return false;
            if (!target.checked) {
                target.click();
                if (!target.checked) {
                    target.checked = true;
                    dispatchInputEvents(target);
                }
            }
            scheduleEmit(100);
            return true;
        },

        setCheckboxValue(key, checked) {
            const chk = findElementByKey(key);
            if (!chk || chk.disabled) return false;
            const desired = !!checked;
            if (chk.checked !== desired) {
                chk.click();
                if (chk.checked !== desired) {
                    chk.checked = desired;
                    dispatchInputEvents(chk);
                }
            }
            scheduleEmit(100);
            return true;
        },

        setDeclarationChecked(checked) {
            return window.jalasiriActions.setCheckboxValue('ContentPlaceHolder1_chkDeclaration', checked);
        },

        submitProgress(fieldValuesJson) {
            try {
                const values = JSON.parse(fieldValuesJson || '{}');
                for (const key of Object.keys(values)) {
                    const el = findElementByKey(key);
                    if (!el || el.readOnly || el.disabled) continue;
                    const tag = el.tagName.toLowerCase();
                    if (tag === 'select') {
                        el.value = values[key] == null ? '' : String(values[key]);
                        dispatchInputEvents(el);
                    } else if (tag === 'input' && (el.type || '').toLowerCase() === 'checkbox') {
                        const desired = !!values[key];
                        if (el.checked !== desired) el.click();
                    } else if (tag === 'input' && (el.type || '').toLowerCase() === 'radio') {
                        window.jalasiriActions.setRadioValue(el.name || key, values[key]);
                    } else {
                        el.value = values[key] == null ? '' : String(values[key]);
                        dispatchInputEvents(el);
                    }
                }
            } catch (ignored) {}
            const chk = document.getElementById('ContentPlaceHolder1_chkDeclaration');
            const page = document.querySelector('main.spt-page') || document.body;
            const btn = findProgressSubmitButton(page);
            if ((chk && !chk.checked) || !btn || btn.disabled) return false;
            btn.click();
            scheduleEmit(700);
            return true;
        }
    };

    let timer = null;
    function scheduleEmit(delayMs) {
        if (timer) clearTimeout(timer);
        timer = setTimeout(() => {
            timer = null;
            advance();
        }, delayMs || 80);
    }

    window.jalasiriEmitNow = () => scheduleEmit(10);

    const observer = new MutationObserver(() => scheduleEmit(80));
    observer.observe(document.documentElement, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['class', 'style', 'hidden', 'aria-expanded', 'disabled', 'checked', 'src', 'readonly', 'maxlength']
    });
    advance();
})();
