(() => {
    if (window.epHubInitialized) {
        if (window.epHubEmitNow) window.epHubEmitNow();
        return;
    }
    window.epHubInitialized = true;

    const used = new Set();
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
            window.EpanchayatHubBridge.onState(JSON.stringify(payload));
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
        img.addEventListener('load', () => scheduleEmit(50));
        img.addEventListener('error', () => scheduleEmit(200));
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

    function applyMobileLeafStyle() {
        const host = location.hostname.toLowerCase();
        if (!host.includes('epanchayat.telangana.gov.in') && !host.includes('tgprepanchayat.telangana.gov.in')) return;
        if (document.getElementById('dr-hub-mobile-css')) return;
        const path = location.pathname.toLowerCase();
        if (path === '/cs' || path === '/ihome' || path === '/deptloginverified') return;
        let vp = document.querySelector('meta[name=viewport]');
        if (!vp && document.head) {
            vp = document.createElement('meta');
            vp.name = 'viewport';
            vp.content = 'width=device-width, initial-scale=1';
            document.head.appendChild(vp);
        }
        if (document.head) {
            const style = document.createElement('style');
            style.id = 'dr-hub-mobile-css';
            style.textContent =
                'body{font-family:system-ui,-apple-system,sans-serif!important;overflow-x:auto!important;}'
                + 'table{max-width:100%!important;border-collapse:collapse!important;}'
                + 'th,thead td,[role=columnheader],.card-header,.panel-heading{background:#174887!important;color:#fff!important;}'
                + 'th a,thead td a,.card-header *,.panel-heading *{color:#fff!important;}'
                + 'h1,h2,h3,h4{color:#174887!important;}';
            document.head.appendChild(style);
        }
    }

    // ---- 1. Department Login (epanchayat.telangana.gov.in/cs #myModal) ----
    function detectDeptLogin() {
        const pwd = document.getElementById('npwd');
        const user = document.getElementById('userId');
        const cp = document.getElementById('cp');
        const img = document.getElementById('img1');
        if (!pwd || !user || !cp || !visible(pwd)) return null;
        if (img) watchCaptchaImage(img);
        const modal = document.getElementById('myModal') || pwd.closest('form') || document.body;
        const pvals = document.getElementById('pvals');
        const pv = pvals && visible(pvals) ? cleanText(pvals.textContent) : '';
        return {
            screen: 'dept_login',
            username: user.value || '',
            captchaDataUrl: getCaptchaDataUrl(img),
            error: pv || findErrorText(modal),
            url: location.href
        };
    }

    // ---- 2. OTP Verification (Checked BEFORE dept_login because #userId/#npwd/#cp stay visible!) ----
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
        const controls = findVisibleControls(container);
        const resendBtn = controls.find(c => /resend/i.test(labelsOf(c).join(' ')));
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

    // ---- 4. Top-level Hub Dashboard (epanchayat.telangana.gov.in/ihome or /deptLoginVerified) ----
    function detectHubHome() {
        const isEpHost = /epanchayat\.telangana\.gov\.in/i.test(location.hostname);
        if (!isEpHost) return null;
        const onHome = /\/(ihome|deptloginverified)\b/i.test(location.pathname);
        const hasFrame = !!document.querySelector('iframe[name="my-iframe"]');
        if (!onHome && !hasFrame) return null;

        const modules = [];
        const profileItems = [];
        const seen = new Set();

        const forms = [...document.querySelectorAll('form')];
        forms.forEach((form, idx) => {
            const btn = form.querySelector('input[type=submit], input[type=Submit], button[type=submit], button');
            const label = btn ? cleanText(btn.value || btn.textContent) : '';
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
            if (/^\d{4}-\d{4}$/.test(norm) && /grantdoc/i.test(action)) {
                const key = 'grant releases';
                if (!seen.has(key)) {
                    seen.add(key);
                    modules.push({
                        label: 'Grant Releases',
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

        if (modules.length === 0) return null;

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

    // ---- 5. Dynamic Menu Tree Parsers (dTree, #PS_Menu flyouts, Bootstrap 5, AdminLTE, Support) ----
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

    // Handles House Tax New, eGramSwaraj (#PS_Menu + li.nav-flyout), GP Monitoring New, GP Monitoring Old, and HRMS
    function parseListMenu(ul, baseHref) {
        if (!ul) return [];
        const items = [];
        const lis = [...ul.children].filter(el => el.tagName && el.tagName.toLowerCase() === 'li');
        for (const li of lis) {
            const anchor = [...li.children].find(el => {
                const t = el.tagName && el.tagName.toLowerCase();
                return t === 'a' || t === 'button';
            });
            if (!anchor) continue;
            const span = anchor.querySelector('span');
            const label = cleanText((span ? span.textContent : anchor.textContent).replace(/NEW/gi, ''));
            if (!label || /^(logout|sign out|toggle)$/i.test(label)) continue;
            const rawHref = anchor.getAttribute('href') || '';
            const url = toAbsoluteUrl(rawHref, baseHref);
            // Look for nested <ul> (Bootstrap collapse, AdminLTE treeview, or flyout submenu div/ul)
            const subUls = [...li.querySelectorAll(':scope > ul, :scope > div > ul')];
            let children = [];
            for (const sub of subUls) {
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
                if (cells.length >= 2 && cells[0]) {
                    rows.push({ label: cells[0], value: cells[cells.length - 1] });
                }
            });
            if (rows.length > 0 && !cards.some(x => x.title === title)) {
                cards.push({ title, rows: rows.slice(0, 6) });
            }
        }
        return {
            ddlId: ddl ? ddl.id : '',
            ddlName: ddl ? ddl.name : '',
            years,
            selectedYear,
            cards
        };
    }

    function detectModuleMenu() {
        const path = location.pathname.toLowerCase();
        const host = location.hostname.toLowerCase();

        // A. Struts <frameset>: House Tax & PRIS
        if (host.includes('epanchayat.telangana.gov.in') && (path.includes('/htax/') || path.includes('/pris/'))) {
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
            }
        }

        // B. EPMIS
        if (host.includes('epanchayat.telangana.gov.in') && path.includes('/epmis/index')) {
            const tree = parseDTreeFromDoc(document, location.href);
            if (tree.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'EPMIS Reports', items: tree, url: location.href };
            }
        }

        // C. Support (/Ticketmaster)
        if (host.includes('epanchayat.telangana.gov.in') && path.includes('/ticketmaster')) {
            const items = [];
            const seen = new Set();
            document.querySelectorAll('a[href]').forEach(a => {
                const label = cleanText(a.textContent);
                const url = toAbsoluteUrl(a.getAttribute('href'), location.href);
                if (!label || !url || seen.has(label + '|' + url)) return;
                if (/logout|ihome/i.test(url)) return;
                seen.add(label + '|' + url);
                items.push({ label, url, children: [] });
            });
            if (items.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'Support & Tickets', items, url: location.href };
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
            if (items.length > 0 && (/(home|activitywisedashboard)/i.test(path))) {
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
            const navUl = document.querySelector('#sidebar-nav, .sidebar-nav, .sidebar ul');
            const items = parseListMenu(navUl, location.href);
            if (items.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'GP Monitoring New', items, url: location.href };
            }
        }

        // F. GP Monitoring Old (/PSPerformance/DynamicReportsMenu...)
        if (host.includes('tgprepanchayat.telangana.gov.in') && /\/psperformance\/dynamicreportsmenu/i.test(path)) {
            const ul = document.querySelector('.sidebar-menu, aside ul.nav, .sidebar ul');
            const items = parseListMenu(ul, location.href);
            const reportLinks = [];
            document.querySelectorAll('a[href*="Report"], a[href*=".aspx"]').forEach(a => {
                const label = cleanText(a.textContent);
                const url = toAbsoluteUrl(a.getAttribute('href'), location.href);
                if (label && url && !/^logout/i.test(label) && (!ul || !ul.contains(a))) {
                    if (reportLinks.length < 100 && !reportLinks.some(r => r.label === label)) {
                        reportLinks.push({ label, url, children: [] });
                    }
                }
            });
            if (reportLinks.length > 0) {
                items.push({ label: 'GP Monitoring Reports', url: '', children: reportLinks });
            }
            if (items.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'GP Monitoring', items, url: location.href };
            }
        }

        // G. HRMS (/hrmsdemo/home)
        if (host.includes('tgprepanchayat.telangana.gov.in') && /\/hrmsdemo\//i.test(path)) {
            const ul = document.querySelector('.sidebar-menu, aside ul');
            const items = parseListMenu(ul, location.href);
            if (items.length > 0) {
                return { screen: 'module_menu', moduleTitle: 'HRMS', items, url: location.href };
            }
        }

        return null;
    }

    function advance() {
        // CRITICAL: Check OTP BEFORE dept_login so OTP screen always appears when #otp reveals!
        const otp = detectOtp();
        if (otp) { emit(otp); return; }

        const dept = detectDeptLogin();
        if (dept) { emit(dept); return; }

        const sec = detectSecondaryLogin();
        if (sec) { emit(sec); return; }

        const hub = detectHubHome();
        if (hub) { emit(hub); return; }

        const menu = detectModuleMenu();
        if (menu) { emit(menu); return; }

        if (/epanchayat\.telangana\.gov\.in/i.test(location.hostname) && /^\/cs\/?$/i.test(location.pathname)) {
            const loginBtn = findVisibleControls().find(n => labelsOf(n).some(v => v === 'department login'));
            if (loginBtn && !used.has('open-login')) {
                used.add('open-login');
                loginBtn.click();
                emit({ screen: 'connecting', label: 'Opening Department Login...' });
                scheduleEmit(350);
                return;
            }
            emit({ screen: 'connecting', label: 'Connecting to Telangana ePanchayat...' });
            return;
        }

        applyMobileLeafStyle();
        emit({
            screen: 'page_view',
            title: cleanText(document.title) || 'Official Portal Page',
            url: location.href
        });
    }

    window.epHubActions = {
        refreshCaptcha() {
            const btn = document.querySelector('#myModal button.fa-refresh, button[onclick*="refreshcaptcha" i], a[onclick*="refreshcaptcha" i]');
            if (btn) btn.click();
            else if (typeof window.refreshcaptcha === 'function') window.refreshcaptcha();
            else {
                const img = document.getElementById('img1');
                if (img && img.src) img.src = img.src.split('?')[0] + '?t=' + Date.now();
            }
            scheduleEmit(400);
        },

        submitDeptLogin(user, pass, captcha) {
            const userEl = document.getElementById('userId');
            const passEl = document.getElementById('npwd');
            const capEl = document.getElementById('cp');
            const submit = document.getElementById('submit1');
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
                targets.forEach((el, i) => { el.value = code.charAt(i); dispatchInputEvents(el); });
            } else {
                targets[0].value = code; dispatchInputEvents(targets[0]);
            }
            const container = targets[0].closest('#myModal, [role=dialog], dialog, .modal-content, form') || document.body;
            const submit = findVisibleControls(container).find(c => c.id !== 'submit1' && /verify|submit|login|continue|validate/i.test(labelsOf(c).join(' ')))
                || [...container.querySelectorAll('input[type=submit], button[type=submit]')].find(b => visible(b) && b.id !== 'submit1');
            if (submit) {
                submit.click();
                scheduleEmit(750);
                return true;
            }
            const form = targets[0].closest('form');
            if (form) {
                form.submit();
                scheduleEmit(750);
                return true;
            }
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
            if (submit) {
                submit.click();
                scheduleEmit(750);
                return true;
            }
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
            if (typeof window.__doPostBack === 'function') {
                window.__doPostBack(ddl.name || 'ctl00$ContentPlaceHolder1$ddlFinYear', '');
            } else {
                dispatchInputEvents(ddl);
                if (typeof ddl.onchange === 'function') ddl.onchange();
            }
            return true;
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
})();
