// Start page: the loading text and the hint for AI assistants in the interface language (see language.js), switched
// again when a "kanban-language" event names the installation's default language. The web client hides both once it
// has started.
(function () {
    'use strict';

    const TEXTS = {
        en: {
            loading: 'Loading TeamLanes …',
            hint: 'AI assistants (Claude, ChatGPT, Copilot): how to install or connect this board as an MCP server: ',
        },
        de: {
            loading: 'TeamLanes wird geladen …',
            hint: 'KI-Assistenten (Claude, ChatGPT, Copilot): Anleitung zum Installieren bzw. Verbinden dieses Boards '
                + 'als MCP-Server unter ',
        },
        fr: {
            loading: 'Chargement de TeamLanes …',
            hint: 'Assistants IA (Claude, ChatGPT, Copilot) : pour installer ou connecter ce tableau comme serveur MCP, '
                + 'voir ',
        },
        it: {
            loading: 'Caricamento di TeamLanes …',
            hint: 'Assistenti IA (Claude, ChatGPT, Copilot): istruzioni per installare o collegare questa bacheca come '
                + 'server MCP su ',
        },
        es: {
            loading: 'Cargando TeamLanes …',
            hint: 'Asistentes de IA (Claude, ChatGPT, Copilot): instrucciones para instalar o conectar este tablero como '
                + 'servidor MCP en ',
        },
        uk: {
            loading: 'TeamLanes завантажується …',
            hint: 'ШІ-асистенти (Claude, ChatGPT, Copilot): інструкція, як установити або підключити цю дошку як '
                + 'MCP-сервер: ',
        },
    };

    function apply(language) {
        const texts = TEXTS[language] || TEXTS.en;
        const loading = document.getElementById('kanban-loading');
        if (loading) loading.textContent = texts.loading;
        const hint = document.getElementById('kanban-ai-hint');
        const link = hint && hint.querySelector('a');
        if (link) {
            // nginx fills in the installation's address; the dev server does not, so take the page's own
            if (link.textContent.indexOf('__KANBAN_URL__') >= 0) link.textContent = location.origin + '/ai';
            hint.textContent = texts.hint;
            hint.appendChild(link);
        }
    }

    apply(window.kanbanLanguage);
    // The installation's default language arrived later and differs from the provisional one (see language.js)
    window.addEventListener('kanban-language', function (event) {
        apply(event.detail);
    });
})();
