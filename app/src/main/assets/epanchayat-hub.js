(() => {
    if (window.epHubInitialized) {
        if (window.epHubEmitNow) window.epHubEmitNow();
        return;
    }
    window.epHubInitialized = true;

    const used = new Set();
    const watchedFrames = new WeakSet();
    const hasBridge = () => !!(window.EpanchayatHubBridge && typeof window.EpanchayatHubBridge.onState === 'function');
    const normalize = v => (v || '').trim().toLowerCase().replace(/\s+/g, ' ');
    const cleanText = v => (v || '').replace(/\s+/g, ' ').trim();
    const visible = node => {
        if (!node) return false;
        if (node.getClientRects().length === 0) return false;
        const s = getComputedStyle(node);
        return s.visibility !== 'hidden' && s.display !== 'none' && parseFloat(s.opacity || '1') > 0;
    };
    const labelsOf = node => [node.textContent, node.getAttribute('value'), node.getAttribute('aria-label')].map(normalize);

    function emit(payload) {
        if (!hasBridge()) return;
        try {
            window.EpanchayatHubBridge.onState(JSON.stringify({...payload, navigationId: window.epNavigationId || 0}));
        } catch (ignored) {}
    }

    function toAbsoluteUrl(href, baseHref) {
        if (!href) return '';
        const h = String(href).trim();
        if (!h || h === '#' || /^javascript:/i.test(h)) return '';
        try {
            return new URL(h, baseHref || location.href).href;
        } catch (e) {
            return '';
        }
    }

    function watchFrames(doc) {
        if (!doc) return;
        doc.querySelectorAll('frame, iframe').forEach(frame => {
            if (watchedFrames.has(frame)) return;
            watchedFrames.add(frame);
            frame.addEventListener('load', () => {
                try {
                    if (frame.contentDocument) watchFrames(frame.contentDocument);
                } catch (ignored) {}
                scheduleEmit(180);
            });
        });
    }

    function getActiveContentDoc() {
        // Inside Struts <frameset> (House Tax / PRIS), prefer the Main content frame for native_page rendering.
        const frames = [...document.querySelectorAll('frame, iframe')];
        const mainFrame = frames.find(f => /^(main|content|body|right)$/i.test(f.name || '') || /welcome|report|list|status|jsp|do/i.test(f.src || ''));
        if (mainFrame) {
            try {
                if (mainFrame.contentDocument && mainFrame.contentDocument.body) return mainFrame.contentDocument;
            } catch (ignored) {}
        }
        return document;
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
        if (force && btn) btn.click();
        else img.src = 'CaptchaServlet?t=' + Date.now() + '_' + seq;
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
        if (!img || img.epHubWatched) return;
        img.epHubWatched = true;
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
        const els = [...container.querySelectorAll(
            '.alert, .alert-danger, .error, .err, .text-danger, [role=alert], span[style*="red"], p[style*="red"], div[style*="red"], font[color*="red"]'
        )].filter(visible);
        for (const el of els) {
            const t = cleanText(el.textContent);
            if (t.length > 0 && t.length < 300) return t;
        }
        return '';
    }

    function findVisibleControls(root) {
        return [...(root || document).querySelectorAll('a, button, input[type=button], input[type=submit], [role=button]')].filter(visible);
    }

    function dispatchInputEvents(el) {
        el.dispatchEvent(new Event('input', { bubbles: true }));
        el.dispatchEvent(new Event('change', { bubbles: true }));
    }

    function detectVisiblePopup(doc) {
        const d = doc || document;
        const selectors = [
            '.swal2-popup', '.sweet-alert', '.modal.show .modal-content',
            '.modal[style*="display: block"] .modal-content',
            '.modal[style*="display:block"] .modal-content',
            '[role="dialog"]', 'dialog[open]', '.toast.show'
        ];
        for (const sel of selectors) {
            for (const el of d.querySelectorAll(sel)) {
                if (!visible(el)) continue;
                if (el.id === 'myModal' || el.closest('#myModal')) continue;
                if (el.querySelector('#npwd, #userId, #otp, #cp')) continue;
                const titleEl = el.querySelector('.modal-title, .swal2-title, h1, h2, h3, h4, h5, strong');
                const bodyEl = el.querySelector('.modal-body, .swal2-html-container, .toast-body, p');
                const title = titleEl ? cleanText(titleEl.textContent) : 'Portal Message';
                const message = bodyEl ? cleanText(bodyEl.textContent) : cleanText(el.textContent);
                if (!message || message.length > 500) continue;
                return { title: title || 'Portal Message', message };
            }
        }
        return null;
    }

    // ---- 1. OTP Verification (MUST run before dept_login because #userId/#npwd/#cp stay visible!) ----
    function detectOtp() {
        const inputs = [...document.querySelectorAll('input')].filter(visible)
            .filter(n => n.type !== 'hidden' && n.type !== 'submit' && n.type !== 'button' && n.type !== 'password');
        const candidateInputs = inputs.filter(n => n.id !== 'userId' && n.id !== 'cp');
        const directOtp = document.getElementById('otp');
        let otpInputs = [];
        if (directOtp && visible(directOtp)) {
            otpInputs = [directOtp];
        } else {
            otpInputs = candidateInputs.filter(n =>
                n.autocomplete === 'one-time-code'
                || /\botp\b|otp/i.test([n.name, n.id, n.placeholder, n.getAttribute('aria-label')].join(' '))
            );
        }
        if (otpInputs.length === 0) {
            const modal = document.getElementById('myModal');
            const submit1 = document.getElementById('submit1');
            if (modal && visible(modal) && submit1 && !visible(submit1) && candidateInputs.length > 0) {
                otpInputs = [candidateInputs[0]];
            } else {
                return null;
            }
        }
        const primary = otpInputs[0];
        const container = primary.closest('#myModal, [role=dialog], dialog, .modal-content, form') || document.body;
        const pvals = document.getElementById('pvals');
        const pvalsText = pvals && visible(pvals) ? cleanText(pvals.textContent) : '';
        const resendBtn = findVisibleControls(container).find(c => /resend/i.test(labelsOf(c).join(' ')));
        let maxLength = 6;
        if (otpInputs.length === 1 && primary.maxLength > 0 && primary.maxLength <= 10) maxLength = primary.maxLength;
        else if (otpInputs.length > 1) maxLength = otpInputs.length;
        const err = pvalsText && /invalid|expired|wrong|fail|error|valid for/i.test(pvalsText)
            ? pvalsText
            : findErrorText(container);
        return {
            screen: 'otp',
            message: pvalsText && !err ? pvalsText : 'Enter the OTP sent to your registered mobile number.',
            error: err,
            maxLength,
            resendAvailable: !!resendBtn,
            url: location.href
        };
    }

    // ---- 2. Department Login (epanchayat.telangana.gov.in/cs #myModal) ----
    function detectDeptLogin() {
        const pwd = modalEl('npwd');
        const user = modalEl('userId');
        const cp = modalEl('cp');
        const img = modalEl('img1');
        if (!pwd || !user || !cp || !visible(pwd)) return null;
        if (img) {
            watchCaptchaImage(img);
            if (!captchaSyncStarted) {
                if (document.readyState === 'complete') {
                    setTimeout(() => syncLiveCaptcha(false), 350);
                } else {
                    window.addEventListener('load', () => setTimeout(() => syncLiveCaptcha(false), 350), { once: true });
                    setTimeout(() => { if (!captchaSyncStarted) syncLiveCaptcha(false); }, 1800);
                }
            }
        }
        const modal = getLoginModal() || pwd.closest('form') || document.body;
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
            url: location.href
        };
    }

    // ---- 3. Secondary Password Login (House Tax New / eGramSwaraj / GP Monitoring New) ----
    function detectSecondaryLogin() {
        const isGpmHost = /tgprepanchayat\.telangana\.gov\.in/i.test(location.hostname);
        if (!isGpmHost) return null;
        const inputs = [...document.querySelectorAll('input')].filter(visible);
        const pwd = inputs.find(n => n.type === 'password');
        if (!pwd) return null;
        const container = pwd.closest('form, .card, .login-card, .login-box') || document.body;
        const user = inputs.find(n => n !== pwd && (n.type === 'text' || n.type === 'email'
            || /user|name|id/i.test([n.name, n.id, n.placeholder].join(' '))));
        let moduleTitle = 'Secondary Login';
        if (/epdept/i.test(location.pathname)) moduleTitle = 'House Tax New';
        else if (/epexpenditure/i.test(location.pathname)) moduleTitle = 'eGramSwaraj';
        else if (/gpmwebnew/i.test(location.pathname)) moduleTitle = 'GP Monitoring New';
        return {
            screen: 'secondary_login',
            moduleTitle,
            username: user ? (user.value || '') : '',
            error: findErrorText(container),
            url: location.href
        };
    }

    let hubConnectingRetries = 0;

    // ---- 4. Top-level Hub Dashboard (epanchayat.telangana.gov.in/ihome or /deptLoginVerified) ----
    function detectHubHome() {
        const isEpHost = /epanchayat\.telangana\.gov\.in/i.test(location.hostname);
        if (!isEpHost) return null;
        const path = location.pathname.toLowerCase();
        const onHome = /\/(ihome|deptloginverified|login)\b/i.test(path);
        const hasFrame = !!document.querySelector('iframe[name="my-iframe"]');
        if (!onHome && !hasFrame) return null;

        const modules = [];
        const profileItems = [];
        const seen = new Set();

        const forms = [...document.querySelectorAll('form')];
        forms.forEach((form, idx) => {
            const btn = form.querySelector('input[type=submit], input[type=Submit], button[type=submit], button, input[type=button]');
            const label = btn ? cleanText(btn.value || btn.textContent || btn.getAttribute('aria-label') || btn.title) : '';
            const action = form.getAttribute('action') || '';
            if (!label) return;
            const norm = normalize(label);

            if (norm === 'view profile' || norm === 'change password' || norm === 'logout') {
                if (!seen.has('p:' + norm)) {
                    seen.add('p:' + norm);
                    profileItems.push({
                        label,
                        formIndex: idx,
                        action: toAbsoluteUrl(action),
                        isLogout: norm === 'logout'
                    });
                }
                return;
            }
            if (norm === 'gram panchayat' || norm === 'mandal praja parishad' || norm === 'zilla praja parishad') {
                return;
            }
            if (norm === 'generate otp to login' || norm === 'login' || norm === 'verify otp') {
                return;
            }
            if (/^\d{4}-\d{4}$/.test(norm) && /grantdoc/i.test(action)) {
                const key = 'grant:' + norm;
                if (!seen.has(key)) {
                    seen.add(key);
                    modules.push({
                        label: cleanText(form.querySelector('legend, h1, h2, h3, h4, .card-title')?.textContent || '') || label,
                        badge: label,
                        key: 'grant_releases',
                        formIndex: idx,
                        action: toAbsoluteUrl(action),
                        needsSecondLogin: false
                    });
                }
                return;
            }
            if (seen.has(norm)) return;
            seen.add(norm);
            const absAction = toAbsoluteUrl(action);
            const needsSecondLogin = /epdept|epexpenditure|gpmwebnew/i.test(absAction)
                || norm === 'house tax new' || norm === 'egramswaraj' || norm === 'gp monitoring new';
            let badge = needsSecondLogin ? '2nd Login' : 'Direct';
            if (norm === 'epmis') badge = '18 Reports';
            else if (norm === 'support') badge = 'Tickets';
            modules.push({
                label,
                badge,
                key: norm.replace(/[^a-z0-9]+/g, '_'),
                formIndex: idx,
                action: absAction,
                needsSecondLogin
            });
        });

        // Fallback: capture visible module buttons/links outside <form> if portal markup changed
        if (modules.length === 0) {
            const knownNames = [
                'house tax', 'house tax new', 'egramswaraj', 'pris',
                'gp monitoring', 'gp monitoring new', 'grant releases',
                'epmis', 'hrms', 'support'
            ];
            document.querySelectorAll('a, button, input[type=submit], input[type=button]').forEach(el => {
                if (!visible(el)) return;
                const label = cleanText(el.value || el.textContent);
                const norm = normalize(label);
                const moduleControl = el.closest('[data-module], .module-card, .module-tile');
                if ((!moduleControl && !knownNames.includes(norm)) || !norm || seen.has(norm)) return;
                seen.add(norm);
                const href = toAbsoluteUrl(el.getAttribute('href') || '', location.href);
                const needsSecondLogin = norm === 'house tax new' || norm === 'egramswaraj' || norm === 'gp monitoring new';
                modules.push({
                    label,
                    badge: needsSecondLogin ? '2nd Login' : (norm === 'epmis' ? '18 Reports' : (norm === 'support' ? 'Tickets' : 'Direct')),
                    key: norm.replace(/[^a-z0-9]+/g, '_'),
                    formIndex: -1,
                    action: href,
                    needsSecondLogin
                });
            });
        }

        // Wait briefly for forms to render; never hang forever on connecting
        if (modules.length === 0) {
            if (/\/(ihome|deptloginverified)\b/i.test(path) && hubConnectingRetries < 4) {
                hubConnectingRetries++;
                scheduleEmit(450);
                return { screen: 'connecting', label: 'Loading ePanchayat modules...' };
            }
            return null;
        }
        hubConnectingRetries = 0;

        let officeInfo = '';
        const candidates = [...document.querySelectorAll('div, span, td, p')]
            .filter(el => el.children.length <= 2 && visible(el))
            .map(el => cleanText(el.textContent))
            .filter(t => /gram panchayat|mandal|district/i.test(t) && t.length > 8 && t.length < 150);
        if (candidates.length > 0) {
            officeInfo = candidates[0].replace(/User Name\s*:\s*\S+/i, '').replace(/\|\s*\|/g, '|').trim();
        }

        return {
            screen: 'hub_home',
            officeInfo,
            modules,
            profileItems,
            url: location.href
        };
    }

    // ---- 5. Dynamic Menu Tree Parsers ----
    function parseDTreeFromDoc(doc, baseHref) {
        if (!doc) return [];
        const scripts = [...doc.querySelectorAll('script')];
        const nodes = new Map();
        const order = [];
        const re = /\.add\(\s*['"]?(-?\d+)['"]?\s*,\s*['"]?(-?\d+)['"]?\s*,\s*(['"])(.*?)\3(?:\s*,\s*(['"])(.*?)\5)?/g;
        for (const s of scripts) {
            const text = s.textContent || '';
            if (!text.includes('.add(')) continue;
            let m;
            re.lastIndex = 0;
            while ((m = re.exec(text)) !== null) {
                const id = m[1];
                const pid = m[2];
                const label = cleanText(m[4].replace(/<[^>]+>/g, ' ').replace(/&amp;/g, '&').replace(/&nbsp;/g, ' '));
                const rawUrl = (m[6] || '').trim();
                if (!label || id === '0') continue;
                const url = toAbsoluteUrl(rawUrl, baseHref);
                nodes.set(id, { id, pid, label, url, children: [] });
                order.push(id);
            }
        }
        if (order.length === 0) return [];
        const roots = [];
        for (const id of order) {
            const node = nodes.get(id);
            if (nodes.has(node.pid)) nodes.get(node.pid).children.push(node);
            else roots.push(node);
        }
        return pruneTree(roots);
    }

    function pruneTree(nodes) {
        const out = [];
        for (const n of nodes) {
            const children = pruneTree(n.children || []);
            if (children.length > 0 || n.url) {
                out.push({ label: n.label, url: children.length > 0 ? '' : (n.url || ''), children });
            }
        }
        return out;
    }

    function portalLabel(control) {
        const copy = control.cloneNode(true);
        copy.querySelectorAll('svg, [aria-hidden=true], .caret').forEach(el => el.remove());
        return cleanText(copy.textContent || '') || cleanText(control.getAttribute('aria-label') || control.title || '');
    }

    // Keep links under their nearest labelled portal section. Unlabelled links stay at this level.
    function addPortalLink(items, groups, anchor, label, url) {
        const sections = [];
        for (let section = anchor.closest('fieldset, section, .panel, .card'); section;
             section = section.parentElement?.closest('fieldset, section, .panel, .card')) {
            sections.unshift(section);
        }
        let target = items;
        for (const section of sections) {
            const heading = section.querySelector(':scope > legend, :scope > h2, :scope > h3, :scope > h4, :scope > .panel-heading, :scope > .card-header');
            const title = heading && portalLabel(heading);
            if (!title || title === label) continue;
            if (!groups.has(section)) {
                const folder = {label: title, url: '', children: []};
                groups.set(section, folder);
                target.push(folder);
            }
            target = groups.get(section).children;
        }
        if (!target.some(item => item.url === url && item.label === label))
            target.push({ label, url, children: [] });
    }

    function parseListMenu(ul, baseHref) {
        if (!ul) return [];
        const items = [];
        const lis = [...ul.children].filter(el => el.tagName && el.tagName.toLowerCase() === 'li');
        for (const li of lis) {
            const anchor = [...li.querySelectorAll('a, button, span, strong, label')].find(el =>
                el.closest('li') === li && el.matches('a, button'))
                || [...li.children].find(el => el.matches('span, strong, label'));
            if (!anchor) continue;
            const label = portalLabel(anchor);
            if (!label || /^(logout|sign out|toggle)$/i.test(label)) continue;
            const rawHref = anchor.getAttribute('href') || '';
            const url = toAbsoluteUrl(rawHref, baseHref);
            const subUls = [...li.querySelectorAll('ul')];
            let children = [];
            for (const sub of subUls.filter(u => u.parentElement.closest('ul') === ul && u.closest('li') === li)) {
                children = children.concat(parseListMenu(sub, baseHref));
            }
            if (children.length > 0 || url) {
                const leafUrl = children.length > 0 ? '' : url;
                const isJalasiri = /soakpitprogress/i.test(leafUrl)
                    || (/monit[oe]ring of water conservation works/i.test(label));
                items.push({
                    label,
                    url: leafUrl,
                    isJalasiriEntry: /soakpitprogress/i.test(leafUrl),
                    highlight: isJalasiri,
                    children
                });
            }
        }
        return items;
    }

    function extractEgramDashboard() {
        const path = location.pathname.toLowerCase();
        if (!path.includes('/epexpenditure/') || !path.includes('activitywisedashboard')) return null;
        const ddl = document.getElementById('ContentPlaceHolder1_ddlFinYear');
        const years = ddl ? [...ddl.options].map(o => ({ value: o.value || '', label: cleanText(o.textContent) })) : [];
        const selectedYear = ddl ? (ddl.value || '') : '';
        const cards = [];
        const candidates = [...document.querySelectorAll('.card, .box, .panel')];
        for (const c of candidates) {
            const titleEl = c.querySelector('.card-header, .card-title, h4, h5, h3');
            const title = titleEl ? cleanText(titleEl.textContent) : '';
            if (!/general fund|finan?ce commission/i.test(title)) continue;
            const rows = [];
            c.querySelectorAll('tr').forEach(tr => {
                const cells = [...tr.querySelectorAll('td, th')].map(td => cleanText(td.textContent));
                if (cells.length >= 2 && cells[0]) rows.push({ label: cells[0], value: cells[cells.length - 1] });
            });
            if (rows.length > 0 && !cards.some(x => x.title === title)) {
                cards.push({ title, rows: rows.slice(0, 6) });
            }
        }
        return { years, selectedYear, cards };
    }

    function detectModuleMenu() {
        const path = location.pathname.toLowerCase();
        const host = location.hostname.toLowerCase();

        // A. Struts <frameset>: House Tax & PRIS
        if (host.includes('epanchayat.telangana.gov.in') && (path.includes('/htax/') || path.includes('/pris/'))) {
            watchFrames(document);
            const frames = [...document.querySelectorAll('frame, iframe')];
            const menuFrame = frames.find(f => /menu/i.test(f.name || '') || /menu/i.test(f.src || ''));
            if (menuFrame) {
                try {
                    const mDoc = menuFrame.contentDocument;
                    if (mDoc) {
                        const baseHref = menuFrame.contentWindow ? menuFrame.contentWindow.location.href : mDoc.URL;
                        const tree = parseDTreeFromDoc(mDoc, baseHref);
                        if (tree.length > 0) {
                            return {
                                screen: 'module_menu',
                                moduleTitle: path.includes('/htax/') ? 'House Tax' : 'PRIS',
                                items: tree,
                                url: location.href
                            };
                        }
                    }
                } catch (ignored) {}
                // Frameset detected, still loading menuForm.do -> stay in connecting instead of dumping to WebView!
                if (/login1\.do/i.test(path)) {
                    return {
                        screen: 'connecting',
                        label: path.includes('/htax/') ? 'Loading House Tax menus...' : 'Loading PRIS menus...'
                    };
                }
            }
        }

        // B. EPMIS
        if (host.includes('epanchayat.telangana.gov.in') && path.includes('/epmis/index')) {
            const tree = parseDTreeFromDoc(document, location.href);
            if (tree.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'EPMIS', items: tree, url: location.href };
            }
        }

        // C. Support (/Ticketmaster)
        if (host.includes('epanchayat.telangana.gov.in') && path.includes('/ticketmaster')) {
            const items = [];
            const nav = document.querySelector('aside ul, nav ul, .sidebar ul');
            const tree = parseListMenu(nav, location.href);
            items.push(...tree);
            const groups = new Map();
            document.querySelectorAll('a[href]').forEach(a => {
                if (tree.length && nav.contains(a)) return;
                const label = cleanText(a.textContent);
                const url = toAbsoluteUrl(a.getAttribute('href'), location.href);
                if (!label || !url) return;
                if (/logout|ihome/i.test(url)) return;
                addPortalLink(items, groups, a, label, url);
            });
            if (items.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'Support', items, url: location.href };
            }
        }

        // D. House Tax New (/ePDept/UI/Home) & eGramSwaraj (/ePExpenditure/UI/...)
        if (host.includes('tgprepanchayat.telangana.gov.in') && (path.includes('/epdept/') || path.includes('/epexpenditure/'))) {
            const psMenu = document.querySelector('#PS_Menu ul, #PS_Menu, #sidebar-nav, .sidebar-nav');
            let items = [];
            if (psMenu) {
                const rootUl = psMenu.tagName.toLowerCase() === 'ul' ? psMenu : psMenu.querySelector('ul');
                items = parseListMenu(rootUl || psMenu, location.href);
            }
            const isEgram = path.includes('/epexpenditure/');
            const dashboard = isEgram ? extractEgramDashboard() : null;
            if (items.length > 0 && /(home|activitywisedashboard)/i.test(path)) {
                return {
                    screen: 'module_menu',
                    moduleTitle: isEgram ? 'eGramSwaraj' : 'House Tax New',
                    items,
                    dashboard,
                    url: location.href
                };
            }
        }

        // E. GP Monitoring New (/GPMWEBNEW/UI/Home)
        if (host.includes('tgprepanchayat.telangana.gov.in') && /\/gpmwebnew\/ui\/home/i.test(path)) {
            const navUl = document.querySelector('#sidebar-nav, .sidebar-nav, .sidebar ul, nav ul');
            const items = parseListMenu(navUl, location.href);
            if (items.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'GP Monitoring New', items, url: location.href };
            }
        }

        // F. GP Monitoring Old (/PSPerformance/DynamicReportsMenu...)
        if (host.includes('tgprepanchayat.telangana.gov.in') && /\/psperformance\/dynamicreportsmenu/i.test(path)) {
            const ul = document.querySelector('.sidebar-menu, aside ul.nav, .sidebar ul, nav ul');
            const items = parseListMenu(ul, location.href);
            const groups = new Map();
            document.querySelectorAll('a[href*="Report"], a[href*=".aspx"]').forEach(a => {
                const label = cleanText(a.textContent);
                const url = toAbsoluteUrl(a.getAttribute('href'), location.href);
                if (label && url && !/^logout/i.test(label) && (!ul || !ul.contains(a))) {
                    addPortalLink(items, groups, a, label, url);
                }
            });
            if (items.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'GP Monitoring', items, url: location.href };
            }
        }

        // G. HRMS (/hrmsdemo/home)
        if (host.includes('tgprepanchayat.telangana.gov.in') && /\/hrmsdemo\//i.test(path)) {
            const ul = document.querySelector('.sidebar-menu, aside ul, nav ul');
            const items = parseListMenu(ul, location.href);
            if (items.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'HRMS', items, url: location.href };
            }
        }

        // Grant releases can open directly to a report, or present a navigation list.
        if (path.includes('grantdoc')) {
            const nav = document.querySelector('aside ul, nav ul, .sidebar ul');
            const items = parseListMenu(nav, location.href);
            if (items.length) return { screen: 'module_menu', moduleTitle: cleanText(document.title), items, url: location.href };
        }
        return null;
    }

    // Keep the live document intact so portal layout, events and postbacks remain authoritative.
    function livePage() {
        const doc = getActiveContentDoc();
        return {screen: 'native_page', title: cleanText(doc.title) || 'ePanchayat', url: location.href};
    }

    function advance() {
        watchFrames(document);

        // 1. OTP Verification (before dept_login!)
        const otp = detectOtp();
        if (otp) { emit(otp); return; }

        // 2. Department Login
        const dept = detectDeptLogin();
        if (dept) { emit(dept); return; }

        // 3. Secondary Password Login
        const sec = detectSecondaryLogin();
        if (sec) { emit(sec); return; }

        // 4. Hub Home (10 module tiles)
        const hub = window.epLeaf ? null : detectHubHome();
        if (hub) { emit(hub); return; }

        // 5. Module Menu Tree (dynamic headers + sub-headers)
        const menu = window.epLeaf ? null : detectModuleMenu();
        if (menu) { emit(menu); return; }

        // 6. Any unauthenticated landing page (/, /cs, /logout, /login) -> auto-open Department Login modal (matches jalasiri-navigation.js!)
        if (/epanchayat\.telangana\.gov\.in/i.test(location.hostname)) {
            const loginBtn = findVisibleControls().find(n => labelsOf(n).some(v => v === 'department login'));
            if (loginBtn && !used.has('open-login-' + location.pathname)) {
                used.add('open-login-' + location.pathname);
                loginBtn.click();
                emit({ screen: 'connecting', label: 'Opening Department Login...' });
                scheduleEmit(350);
                return;
            }
            if (loginBtn) {
                emit({ screen: 'connecting', label: 'Opening Department Login...' });
                scheduleEmit(350);
                return;
            }
            if (/^\/(cs|logout|index|login)?\/?$/i.test(location.pathname)) {
                emit({ screen: 'connecting', label: 'Connecting to Telangana ePanchayat...' });
                return;
            }
        }

        // 7. Universal Dynamic Native Page Renderer (NO forced fallback to raw WebView!)
        emit(livePage());
    }

    function findActiveEl(key) {
        const doc = getActiveContentDoc();
        return doc.getElementById(key) || doc.getElementsByName(key)[0]
            || document.getElementById(key) || document.getElementsByName(key)[0] || null;
    }

    window.epHubActions = {
        refreshCaptcha() {
            syncLiveCaptcha(true);
        },

        submitDeptLogin(user, pass, captcha) {
            const userEl = modalEl('userId');
            const passEl = modalEl('npwd');
            const capEl = modalEl('cp');
            const submit = modalEl('submit1');
            if (!userEl || !passEl || !submit) return false;
            userEl.value = user || ''; dispatchInputEvents(userEl);
            passEl.value = pass || ''; dispatchInputEvents(passEl);
            if (capEl) { capEl.value = captcha || ''; dispatchInputEvents(capEl); }
            submit.click();
            scheduleEmit(650);
            return true;
        },

        submitOtp(otp) {
            const code = String(otp || '').trim();
            const directOtp = document.getElementById('otp');
            let targets = [];
            if (directOtp && visible(directOtp)) targets = [directOtp];
            else {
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
                targets.forEach((el, i) => { el.value = code.charAt(i); dispatchInputEvents(el); });
            } else {
                targets[0].value = code; dispatchInputEvents(targets[0]);
            }
            const container = targets[0].closest('#myModal, [role=dialog], dialog, .modal-content, form') || document.body;
            const submit = findVisibleControls(container).find(c => c.id !== 'submit1' && /verify|submit|login|continue|validate/i.test(labelsOf(c).join(' ')))
                || [...container.querySelectorAll('input[type=submit], button[type=submit]')].find(b => visible(b) && b.id !== 'submit1');
            if (submit) { submit.click(); scheduleEmit(750); return true; }
            const form = targets[0].closest('form');
            if (form) { form.submit(); scheduleEmit(750); return true; }
            return false;
        },

        resendOtp() {
            const btn = findVisibleControls(document).find(c => /resend/i.test(labelsOf(c).join(' ')));
            if (btn) { btn.click(); scheduleEmit(500); return true; }
            return false;
        },

        submitSecondaryLogin(pass) {
            const passEl = [...document.querySelectorAll('input[type=password]')].find(visible);
            if (!passEl) return false;
            passEl.value = pass || '';
            dispatchInputEvents(passEl);
            const container = passEl.closest('form') || document.body;
            const submit = findVisibleControls(container).find(c => /continue|sign in|login|submit/i.test(labelsOf(c).join(' ')))
                || container.querySelector('input[type=submit], button[type=submit], button');
            if (submit) { submit.click(); scheduleEmit(750); return true; }
            return false;
        },

        openFormByIndex(idx) {
            const forms = [...document.querySelectorAll('form')];
            const form = forms[idx];
            if (!form) return false;
            form.target = '_self';
            const btn = form.querySelector('input[type=submit], input[type=Submit], button[type=submit], button');
            if (btn) btn.click();
            else form.submit();
            emit({ screen: 'connecting', label: 'Opening selected module...' });
            return true;
        },

        selectPlanYear(value) {
            const ddl = document.getElementById('ContentPlaceHolder1_ddlFinYear');
            if (!ddl) return false;
            ddl.value = value || '';
            if (typeof window.__doPostBack === 'function') window.__doPostBack(ddl.name || 'ctl00$ContentPlaceHolder1$ddlFinYear', '');
            else { dispatchInputEvents(ddl); if (typeof ddl.onchange === 'function') ddl.onchange(); }
            return true;
        },

        setPageField(key, value) {
            const el = findActiveEl(key);
            if (!el || el.readOnly || el.disabled) return false;
            el.value = value == null ? '' : String(value);
            dispatchInputEvents(el);
            return true;
        },

        setPageSelect(key, value) {
            const el = findActiveEl(key);
            if (!el || el.disabled) return false;
            el.value = value == null ? '' : String(value);
            const win = el.ownerDocument && el.ownerDocument.defaultView ? el.ownerDocument.defaultView : window;
            if (/__doPostBack/i.test(el.getAttribute('onchange') || '') && typeof win.__doPostBack === 'function') {
                win.__doPostBack(el.name || key, '');
            } else {
                dispatchInputEvents(el);
                if (typeof el.onchange === 'function') el.onchange();
            }
            scheduleEmit(250);
            return true;
        },

        setPageCheck(key, checked) {
            const el = findActiveEl(key);
            if (!el || el.disabled) return false;
            const d = !!checked;
            if (el.checked !== d) { el.click(); if (el.checked !== d) { el.checked = d; dispatchInputEvents(el); } }
            scheduleEmit(150);
            return true;
        },

        setPageRadio(name, value) {
            const doc = getActiveContentDoc();
            const target = [...doc.getElementsByName(name)].find(r => (r.value || '') === String(value) || r.id === String(value));
            if (!target || target.disabled) return false;
            if (!target.checked) { target.click(); if (!target.checked) { target.checked = true; dispatchInputEvents(target); } }
            scheduleEmit(150);
            return true;
        },

        clickPageButton(id, name, label) {
            const doc = getActiveContentDoc();
            let btn = id ? doc.getElementById(id) : null;
            if (!btn && name) btn = doc.getElementsByName(name)[0];
            if (!btn && label) {
                btn = [...doc.querySelectorAll('input[type=submit], input[type=button], button')]
                    .filter(visible)
                    .find(b => cleanText(b.value || b.textContent) === label);
            }
            if (!btn) return false;
            btn.click();
            scheduleEmit(450);
            return true;
        },

        dismissPopup() {
            const doc = getActiveContentDoc();
            const selectors = [
                '.swal2-confirm', '.sweet-alert button.confirm',
                '.modal.show button[data-bs-dismiss]', '.modal.show .btn-primary',
                '.modal.show .btn-close', '.modal[style*="display: block"] button'
            ];
            for (const sel of selectors) {
                const btn = [...doc.querySelectorAll(sel)].find(visible);
                if (btn) { btn.click(); scheduleEmit(150); return true; }
            }
            return false;
        }
    };

    let timer = null;
    function scheduleEmit(ms) {
        if (timer) clearTimeout(timer);
        timer = setTimeout(() => { timer = null; advance(); }, ms || 120);
    }

    window.epHubEmitNow = () => scheduleEmit(10);

    const observer = new MutationObserver(() => scheduleEmit(150));
    observer.observe(document.documentElement, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['class', 'style', 'hidden', 'src']
    });
    advance();
    setTimeout(() => advance(), 250);
    setTimeout(() => advance(), 900);
})();
