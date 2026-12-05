// Help pages: each page holds its content once per language as <div class="lang" lang="xx"> (nav, main and footer);
// the block of the interface language (window.kanbanLanguage from /language.js, English as fallback) is shown and
// titles the page, the others stay hidden; a later "kanban-language" event switches the block. Without script the
// English block shows.
//
// Within every block: a copy button next to every element marked with data-copy. The copied text is the
// attribute's value if it has one, otherwise the element's text. The default-board field (input.board) puts the
// board it holds into every element marked with data-board, whose value is the sentence up to the board name
// ("Merk dir: Mein Standard-Board im Kanban ist "), so the copy buttons copy it; the server address stays the same for
// every board. On an installation without sign-in (GET /api/access answers mode "open") the notes marked with
// data-open-mode are shown. Links marked with data-account point to the account console of the sign-in server
// (oidcUrl of GET /api/access + /account). The installation's address comes from nginx, which replaces __KANBAN_URL__
// and __KANBAN_HOST__ (see client/nginx); the dev server does not, so placeholders left over are filled in from the
// page's own address. Loaded from 'self' (no inline script, the CSP stays strict).
(function () {
    'use strict';

    const LABELS = {
        en: { copy: 'Copy', done: 'Copied', failed: 'Please select and copy' },
        de: { copy: 'Kopieren', done: 'Kopiert', failed: 'Bitte markieren und kopieren' },
        fr: { copy: 'Copier', done: 'Copié', failed: 'Sélectionne et copie' },
        it: { copy: 'Copia', done: 'Copiato', failed: 'Seleziona e copia' },
        es: { copy: 'Copiar', done: 'Copiado', failed: 'Selecciona y copia' },
        uk: { copy: 'Копіювати', done: 'Скопійовано', failed: 'Виділіть і скопіюйте' },
    };
    const RESET_MILLIS = 2000;
    const DEFAULT_BOARD = 'cms';

    // Dev server only: nginx has not filled in the address, so take it from the page itself
    if (document.body.innerHTML.indexOf('__KANBAN_') >= 0) {
        document.body.innerHTML = document.body.innerHTML
            .split('__KANBAN_URL__').join(location.origin)
            .split('__KANBAN_HOST__').join(location.host);
    }

    const blocks = Array.prototype.slice.call(document.querySelectorAll('div.lang[lang]'));
    if (!blocks.length) return;

    // Shows the block of language, else the English one, and titles the page after it
    function show(language) {
        const shown = blocks.filter(function (block) { return block.lang === language; })[0]
            || blocks.filter(function (block) { return block.lang === 'en'; })[0]
            || blocks[0];
        blocks.forEach(function (block) {
            block.hidden = block !== shown;
        });
        document.documentElement.lang = shown.lang;
        const heading = shown.querySelector('h1');
        if (heading) document.title = heading.textContent.trim();
    }

    function copy(element, button, labels) {
        const text = element.dataset.copy || element.textContent.trim();
        const flash = function (label) {
            button.textContent = label;
            window.setTimeout(function () {
                button.textContent = labels.copy;
            }, RESET_MILLIS);
        };
        if (!navigator.clipboard) {
            flash(labels.failed);
            return;
        }
        navigator.clipboard.writeText(text).then(function () {
            flash(labels.done);
        }, function () {
            flash(labels.failed);
        });
    }

    // Lowercase letters, digits and '-', as the server accepts them; an empty field means the default board
    function boardName(typed) {
        return typed.toLowerCase().replace(/[^a-z0-9-]/g, '').replace(/^-+/, '').slice(0, 32);
    }

    // The default-board field of one block fills the sentences of that block
    function setUpBoardField(block) {
        const field = block.querySelector('input.board');
        if (!field) return;
        field.addEventListener('input', function () {
            const cleaned = boardName(field.value);
            if (cleaned !== field.value) {
                // Keep the caret where it was: rewriting the value would otherwise move it to the end
                const caret = boardName(field.value.slice(0, field.selectionStart)).length;
                field.value = cleaned;
                field.setSelectionRange(caret, caret);
            }
            const board = cleaned || DEFAULT_BOARD;
            block.querySelectorAll('[data-board]').forEach(function (element) {
                element.textContent = element.dataset.board + board + '.';
            });
        });
    }

    function setUpCopyButtons(block) {
        const labels = LABELS[block.lang] || LABELS.en;
        block.querySelectorAll('[data-copy]').forEach(function (element) {
            const wrapper = document.createElement(element.tagName === 'PRE' ? 'div' : 'span');
            wrapper.className = 'copyable';
            element.replaceWith(wrapper);
            wrapper.appendChild(element);
            const button = document.createElement('button');
            button.type = 'button';
            button.className = 'copy';
            button.textContent = labels.copy;
            button.setAttribute('aria-live', 'polite');
            button.addEventListener('click', function () {
                copy(element, button, labels);
            });
            wrapper.appendChild(button);
        });
    }

    if (window.fetch) {
        fetch('/api/access', { cache: 'no-cache' }).then(function (response) {
            return response.ok ? response.json() : null;
        }).then(function (access) {
            if (access && access.oidcUrl) {
                document.querySelectorAll('a[data-account]').forEach(function (link) {
                    link.href = access.oidcUrl.replace(/\/+$/, '') + '/account';
                });
            }
            if (access && access.mode === 'open') {
                document.querySelectorAll('[data-open-mode]').forEach(function (element) {
                    element.hidden = false;
                });
            }
        }, function () {
            // Server not reachable: the page stays as it is, for the installation with sign-in
        });
    }

    blocks.forEach(function (block) {
        setUpBoardField(block);
        setUpCopyButtons(block);
    });
    show(window.kanbanLanguage || 'en');
    // The installation's default language arrived later and differs from the provisional one (see language.js)
    window.addEventListener('kanban-language', function (event) {
        show(event.detail);
    });
})();
