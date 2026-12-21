(function (profile, villageId) {
    const key = value => (value || '').toLowerCase().replace(/[^\p{L}\p{M}\p{N}]/gu, '');
    const visible = element => element.getClientRects().length !== 0;
    function visibleSelects(root) {
        const controls = Array.from(root.querySelectorAll('select')).filter(visible);
        for (const frame of root.querySelectorAll('iframe, frame')) {
            if (visible(frame) && frame.contentDocument) {
                controls.push(...visibleSelects(frame.contentDocument));
            }
        }
        return controls;
    }
    function controlName(control) {
        return key(control.getAttribute('aria-label') || control.value || control.textContent || control.title);
    }
    function setReportNavigation(root) {
        const doc = root.ownerDocument || root;
        if (!doc.demandRegisterNavigation) {
            doc.demandRegisterNavigation = true;
            const selector = 'a, button, input[type=button], input[type=submit], [role=button]';
            doc.addEventListener('click', event => {
                const control = event.target.closest && event.target.closest(selector);
                if (!control) return;
                const name = controlName(control);
                if (name !== 'exit' && name !== 'back') return;
                event.preventDefault();
                event.stopImmediatePropagation();
                if (name === 'back') doc.defaultView.location.href = 'demandregister://house-tax/back';
            }, true);
            const disableExit = () => {
                for (const control of doc.querySelectorAll(selector)) {
                    if (controlName(control) !== 'exit') continue;
                    if (!control.hasAttribute('aria-disabled')) control.setAttribute('aria-disabled', 'true');
                    if ('disabled' in control && !control.disabled) control.disabled = true;
                    control.tabIndex = -1;
                }
            };
            disableExit();
            new MutationObserver(disableExit).observe(doc.documentElement, {childList: true, subtree: true});
        }
        for (const frame of doc.querySelectorAll('iframe, frame')) {
            if (frame.contentDocument) setReportNavigation(frame.contentDocument);
            if (!frame.demandRegisterNavigation) {
                frame.demandRegisterNavigation = true;
                frame.addEventListener('load', () => {
                    if (frame.contentDocument) setReportNavigation(frame.contentDocument);
                });
            }
        }
    }
    setReportNavigation(document);
    const selects = visibleSelects(document);
    const fields = [
        /^(district|dist)(name|id|code|s)?$/,
        /^(mandal|block)(name|id|code|s)?$/,
        /^(grampanchayat|panchayat|gp|village)(name|id|code|s)?$/
    ];
    function identify(select, pattern) {
        const labels = Array.from(select.labels || [], label => label.textContent);
        const previous = select.previousElementSibling;
        if (previous && previous.tagName === 'LABEL') labels.push(previous.textContent);
        const cell = select.closest('td, th');
        const headingRow = cell && cell.parentElement.previousElementSibling;
        const headingCell = headingRow && headingRow.cells && headingRow.cells[cell.cellIndex];
        if (headingCell) labels.push(headingCell.textContent);
        return [select.id, select.name, select.getAttribute('aria-label'), ...labels,
            ...Array.from(select.options).filter(option => /^(select|choose)/.test(key(option.textContent)))
                .map(option => option.textContent)]
            .some(value => pattern.test(key(value).replace(/^(select|choose|ddl)/, '')));
    }
    const location = fields.map(pattern => selects.filter(select => identify(select, pattern)));
    if (location.every(matches => matches.length === 0)) return 'no-form';
    if (location.some(matches => matches.length !== 1)) return 'waiting';
    const controls = location.map(matches => matches[0]);
    if (new Set(controls).size !== fields.length) return 'waiting';
    for (let index = 0; index < controls.length; index++) {
        const select = controls[index];
        if (index === 2 && !villageId) {
            const entries = Array.from(select.options).filter(o => !o.disabled && o.value && o.value !== '0');
            if (!entries.length) return 'waiting';
            return entries.map(o => [o.value, o.textContent.trim()]);
        }
        const options = Array.from(select.options).filter(option =>
            !option.disabled && option.value && (index === 2 ? option.value === villageId : key(option.textContent) === key(profile[index])));
        if (options.length !== 1) return 'waiting';
        if (select.selectedIndex !== options[0].index) {
            select.selectedIndex = options[0].index;
            select.dispatchEvent(new select.ownerDocument.defaultView.Event('change', { bubbles: true }));
            return 'waiting';
        }
    }
    controls.forEach(select => {
        select.style.pointerEvents = 'none';
        select.tabIndex = -1;
        select.setAttribute('aria-disabled', 'true');
    });
    return 'ready';
})
