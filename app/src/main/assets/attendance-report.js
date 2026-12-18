(function () {
    const clean = value => value.replace(/\s+/g, ' ').trim();
    function official(link) {
        if (!link) return null;
        const url = new URL(link.href, location.href);
        return url.protocol === 'https:' &&
            ['vbgramg.dord.gov.in', 'vbgramgrep.dord.gov.in'].includes(url.hostname) &&
            /\/NMMS_DailyAttendance\.aspx$/i.test(url.pathname) ? url.href : null;
    }
    if (/\/home\.aspx$/i.test(location.pathname)) {
        const link = Array.from(document.links).find(item => /view attendance report/i.test(item.textContent));
        return {entry: official(link)};
    }
    const filters = Array.from(document.querySelectorAll('select'));
    const state = filters.find(select => Array.from(select.options).some(option => option.text.trim() === 'ALL'));
    const date = filters.find(select => /^\d{2}\/\d{2}\/\d{4}$/.test(select.options[0]?.text.trim() || ''));
    const levels = ['States/UTs', 'Districts', 'Blocks', 'Panchayats'];
    const table = Array.from(document.querySelectorAll('table')).find(element =>
        Array.from(element.rows).some(row => Array.from(row.cells).some(cell => levels.includes(clean(cell.textContent)))));
    const header = table && Array.from(table.rows).find(row =>
        Array.from(row.cells).some(cell => levels.includes(clean(cell.textContent))));
    const rows = table && Array.from(table.rows).filter(row => row.cells.length === 5 &&
        /^\d+$/.test(clean(row.cells[0].textContent)) &&
        clean(row.cells[1].textContent) && /[\p{L}]/u.test(clean(row.cells[1].textContent))).map(row => ({
            name: clean(row.cells[1].textContent),
            works: clean(row.cells[2].textContent),
            muster: clean(row.cells[3].textContent),
            persondays: clean(row.cells[4].textContent),
            next: official(row.cells[1].querySelector('a'))
        }));
    window.demandAttendanceSubmit = (stateName, attendanceDate, skill) => {
        const button = Array.from(document.querySelectorAll('input[type=submit],button'))
            .find(item => clean(item.value || item.textContent).toLowerCase() === 'show attendance');
        const stateOption = state && Array.from(state.options).find(option => clean(option.text) === stateName);
        if (!button || !stateOption) return false;
        state.value = stateOption.value;
        if (date && attendanceDate) {
            const option = Array.from(date.options).find(item => clean(item.text) === attendanceDate);
            if (!option) return false;
            date.value = option.value;
        }
        const radio = Array.from(document.querySelectorAll('label')).find(item =>
            clean(item.textContent).toLowerCase() === skill.toLowerCase());
        if (radio && radio.control) radio.control.checked = true;
        else if (skill === 'Skilled') return false;
        button.click();
        return true;
    };
    return {
        level: header ? levels.indexOf(clean(header.cells[1].textContent)) : -1,
        states: state ? Array.from(state.options).map(option => clean(option.text)).filter(name => name !== 'ALL') : [],
        dates: date ? Array.from(date.options).map(option => clean(option.text)) : [],
        date: date ? clean(date.options[date.selectedIndex].text) : '',
        rows: rows || []
    };
})()
