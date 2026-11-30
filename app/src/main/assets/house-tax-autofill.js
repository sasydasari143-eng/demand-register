(function (profile) {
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
        const options = Array.from(select.options).filter(option =>
            !option.disabled && option.value && key(option.textContent) === key(profile[index]));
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
