(() => {
    if (window.jalasiriNavigation) return;
    window.jalasiriNavigation = true;
    const used = new Set();
    const fitted = new WeakSet();
    const normalize = value => (value || '').trim().toLowerCase().replace(/\s+/g, ' ');
    const visible = node => node.getClientRects().length && getComputedStyle(node).visibility === 'visible';
    const labels = node => [node.textContent, node.getAttribute('value'), node.getAttribute('aria-label')]
        .map(normalize);
    function click(label, matches, controls) {
        if (used.has(label)) return false;
        const matchesExactly = controls.filter(node => labels(node).some(matches));
        if (matchesExactly.length !== 1) return false;
        used.add(label);
        matchesExactly[0].click();
        return true;
    }
    function fitLogin(input) {
        const card = input.closest('[role=dialog], dialog, .modal-content, form') || input.parentElement;
        if (!card || fitted.has(card)) return;
        fitted.add(card);
        const viewport = document.querySelector('meta[name=viewport]') || document.createElement('meta');
        viewport.name = 'viewport';
        viewport.content = 'width=device-width, initial-scale=1';
        if (!viewport.parentNode) document.head.append(viewport);
        card.style.boxSizing = 'border-box';
        card.style.maxWidth = 'calc(100vw - 24px)';
        requestAnimationFrame(() => card.scrollIntoView({block: 'center', inline: 'center'}));
    }
    function advance() {
        const inputs = [...document.querySelectorAll('input')].filter(visible);
        const login = inputs.find(node => node.type === 'password'
            || node.autocomplete === 'one-time-code'
            || /otp/i.test([node.name, node.id, node.placeholder].join(' ')));
        if (login) {
            fitLogin(login);
            return;
        }
        if (inputs.some(node => node.tagName === 'INPUT' && node.closest('form')
            && /work type|soak pits/i.test(node.closest('form').textContent))) return;
        const controls = [...document.querySelectorAll('a, button, input[type=button], [role=button]')]
            .filter(visible);
        const workSection = value => /^monit[oe]ring of water conservation works under vbgramg/.test(value);
        const workGroups = controls.filter(node => labels(node).some(workSection));
        if (workGroups.length === 1) {
            const group = workGroups[0];
            // Wait for the submenu so the report link is never selected in place of the entry.
            if (click('progress-entry', value => value === 'progress entry', controls)) return;
            if (group.getAttribute('aria-expanded') !== 'true'
                && !used.has('progress-entry')
                && click('water-conservation', workSection, [group])) {
                requestAnimationFrame(advance);
            }
            return;
        }
        if (click('monitoring', value => value === 'gp monitoring new' || value === 'new gp monitoring', controls)) return;
        click('login', value => value === 'department login', controls);
    }
    let queued = false;
    const observer = new MutationObserver(() => {
        if (queued) return;
        queued = true;
        requestAnimationFrame(() => {
            queued = false;
            advance();
        });
    });
    observer.observe(document.documentElement, {childList: true, subtree: true, attributes: true,
        attributeFilter: ['class', 'style', 'hidden', 'aria-expanded']});
    advance();
})();
