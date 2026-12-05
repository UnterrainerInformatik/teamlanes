// The interface language of the static pages (start page, help pages), resolved as the web client does: the address
// parameter lang=<code> (not stored), then the choice of the client's user menu (localStorage "kanban.language"),
// then the first of the browser's languages that is one of the six, else the installation's default language. Sets the
// page's lang attribute and offers the result as window.kanbanLanguage. Loaded from 'self' (no inline script, the CSP
// stays strict).
//
// The default language comes from GET /api/access (defaultLanguage). It is asked for only when the default is needed;
// until it answers, German stands in (the backend's own default). When the answer names another language, the page
// switches: window.kanbanLanguage and the lang attribute change and a "kanban-language" event (detail: the code) is
// dispatched on window, which help.js and start.js follow.
(function () {
    'use strict';

    const SUPPORTED = ['en', 'de', 'fr', 'it', 'es', 'uk'];
    const STORAGE_KEY = 'kanban.language';
    const PROVISIONAL_DEFAULT = 'de';

    function primary(tag) {
        const code = String(tag || '').trim().split(/[-_]/)[0].toLowerCase();
        return SUPPORTED.indexOf(code) >= 0 ? code : null;
    }

    function stored() {
        try {
            return window.localStorage.getItem(STORAGE_KEY);
        } catch (e) {
            // Storage blocked (privacy settings): no stored choice
            return null;
        }
    }

    // The language without the installation default, or null when the default decides
    function resolve() {
        const address = primary(new URLSearchParams(window.location.search).get('lang'));
        if (address) return address;
        const choice = primary(stored());
        if (choice) return choice;
        const browser = navigator.languages && navigator.languages.length ? navigator.languages : [navigator.language];
        for (let i = 0; i < browser.length; i++) {
            const code = primary(browser[i]);
            if (code) return code;
        }
        return null;
    }

    function apply(language) {
        document.documentElement.lang = language;
        window.kanbanLanguage = language;
    }

    const resolved = resolve();
    apply(resolved || PROVISIONAL_DEFAULT);
    if (resolved || !window.fetch) return;

    fetch('/api/access', { cache: 'no-cache' }).then(function (response) {
        return response.ok ? response.json() : null;
    }).then(function (access) {
        const language = access && primary(access.defaultLanguage);
        if (language && language !== window.kanbanLanguage) {
            apply(language);
            window.dispatchEvent(new CustomEvent('kanban-language', { detail: language }));
        }
    }, function () {
        // Server not reachable: German stays
    });
})();
