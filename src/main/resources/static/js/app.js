(() => {
    'use strict';

    const API = '/api/game';
    const MP_API = '/api/multiplayer';
    const GLYPHS = { KING: '♚', QUEEN: '♛', ROOK: '♜', BISHOP: '♝', KNIGHT: '♞', PAWN: '♟' };
    const PIECE_NAMES = { KING: 'Король', QUEEN: 'Ферзь', ROOK: 'Ладья', BISHOP: 'Слон', KNIGHT: 'Конь', PAWN: 'Пешка' };
    const VALUES = { QUEEN: 9, ROOK: 5, BISHOP: 3, KNIGHT: 3, PAWN: 1, KING: 0 };
    const COLOR_NAMES = { WHITE: 'Белые', BLACK: 'Чёрные' };
    const PROMOTION_CHOICES = ['QUEEN', 'ROOK', 'BISHOP', 'KNIGHT'];
    const FILES = 'abcdefgh';
    const TOKEN_KEY = 'chess.mp.tokens';
    const CODES_KEY = 'chess.mp.codes';
    const LAST_GAME_KEY = 'chess.mp.lastGame';
    const PLAYER_NAME_KEY = 'chess.playerName';
    const TIME_PRESET_KEY = 'chess.timePreset';
    const TIME_CATEGORY_NAMES = {
        UNLIMITED: 'Без времени',
        BULLET: 'Пуля',
        BLITZ: 'Блиц',
        RAPID: 'Рапид',
        CLASSICAL: 'Классика'
    };

    const boardEl = document.getElementById('board');
    const statusEl = document.getElementById('status');
    const movesEl = document.getElementById('moves');
    const promotionEl = document.getElementById('promotion');
    const promotionChoicesEl = document.getElementById('promotion-choices');
    const promotionCancelEl = document.getElementById('promotion-cancel');
    const toastEl = document.getElementById('toast');
    const undoBtn = document.getElementById('undo-btn');
    const newBtn = document.getElementById('new-btn');
    const flipBtn = document.getElementById('flip-btn');
    const stripTop = document.getElementById('strip-top');
    const stripBottom = document.getElementById('strip-bottom');
    const hintEl = document.getElementById('hint');

    const modeLocalBtn = document.getElementById('mode-local-btn');
    const modeMpBtn = document.getElementById('mode-mp-btn');
    const localActions = document.getElementById('local-actions');
    const mpActions = document.getElementById('mp-actions');
    const mpLobbyBtn = document.getElementById('mp-lobby-btn');
    const mpTakebackBtn = document.getElementById('mp-takeback-btn');
    const mpFlipBtn = document.getElementById('mp-flip-btn');
    const gameView = document.getElementById('game-view');
    const lobbyView = document.getElementById('lobby-view');
    const mpCard = document.getElementById('mp-card');
    const mpInfo = document.getElementById('mp-info');
    const mpActionsList = document.getElementById('mp-actions-list');

    const playerNameInput = document.getElementById('player-name');
    const gameNameInput = document.getElementById('game-name');
    const createGameBtn = document.getElementById('create-game-btn');
    const joinCodeInput = document.getElementById('join-code');
    const joinCodeBtn = document.getElementById('join-code-btn');
    const lobbyListEl = document.getElementById('lobby-list');
    const resumeCard = document.getElementById('resume-card');
    const resumeInfo = document.getElementById('resume-info');
    const resumeBtn = document.getElementById('resume-btn');
    const timePresetsEl = document.getElementById('time-presets');
    const timeCustomEl = document.getElementById('time-custom');
    const timeMinutesInput = document.getElementById('time-minutes');
    const timeIncrementInput = document.getElementById('time-increment');

    const squares = new Map();

    let mode = 'local';
    let view = 'game';
    let state = null;
    let selected = null;
    let flipped = localStorage.getItem('chess.flipped') === '1';
    let mpFlipped = false;
    let pendingPromotion = null;
    let busy = false;
    let toastTimer = null;
    let drag = null;
    let suppressClick = false;

    let mp = null;
    let mpToken = null;
    let mpSocket = null;
    let mpSocketGameId = null;
    let mpReconnectTimer = null;
    let lobbySocket = null;
    let lobbyReconnectTimer = null;
    let lobbyGames = [];
    let clockOffsetMs = 0;
    let clockTimer = null;

    function key(row, col) {
        return row + ',' + col;
    }

    function isMultiplayer() {
        return mode === 'multiplayer';
    }

    function isFlipped() {
        return isMultiplayer() ? mpFlipped : flipped;
    }

    function loadMap(storageKey) {
        try {
            return JSON.parse(localStorage.getItem(storageKey) || '{}');
        } catch (error) {
            return {};
        }
    }

    function saveMap(storageKey, map) {
        localStorage.setItem(storageKey, JSON.stringify(map));
    }

    function getToken(gameId) {
        return loadMap(TOKEN_KEY)[gameId] || null;
    }

    function saveToken(gameId, token) {
        const tokens = loadMap(TOKEN_KEY);
        tokens[gameId] = token;
        saveMap(TOKEN_KEY, tokens);
    }

    function saveCode(code, gameId) {
        if (!code) {
            return;
        }
        const codes = loadMap(CODES_KEY);
        codes[code.toUpperCase()] = gameId;
        saveMap(CODES_KEY, codes);
    }

    function getGameIdByCode(code) {
        return loadMap(CODES_KEY)[code.toUpperCase()] || null;
    }

    function getPlayerName() {
        const value = playerNameInput.value.trim();
        return value || 'Игрок';
    }

    function initBoard() {
        boardEl.innerHTML = '';
        squares.clear();
        for (let row = 0; row < 8; row++) {
            for (let col = 0; col < 8; col++) {
                const square = document.createElement('div');
                square.className = 'square ' + ((row + col) % 2 === 0 ? 'light' : 'dark');
                square.dataset.row = String(row);
                square.dataset.col = String(col);
                boardEl.appendChild(square);
                squares.set(key(row, col), square);
            }
        }
    }

    function findKing(color) {
        for (let row = 0; row < 8; row++) {
            for (let col = 0; col < 8; col++) {
                const piece = state.board[row][col];
                if (piece && piece.type === 'KING' && piece.color === color) {
                    return { row, col };
                }
            }
        }
        return null;
    }

    function findLegalMove(fromRow, fromCol, toRow, toCol) {
        return state.legalMoves.find(move =>
            move.fromRow === fromRow && move.fromCol === fromCol
            && move.toRow === toRow && move.toCol === toCol);
    }

    function needsPromotion(move) {
        const piece = state.board[move.fromRow][move.fromCol];
        return piece && piece.type === 'PAWN' && (move.toRow === 0 || move.toRow === 7);
    }

    function canInteract() {
        if (busy || !state || state.gameOver || pendingPromotion) {
            return false;
        }
        if (isMultiplayer()) {
            return Boolean(mp) && mp.status === 'ACTIVE' && mp.yourColor === state.sideToMove;
        }
        return true;
    }

    function canRequestTakeback() {
        return Boolean(mp) && mp.status === 'ACTIVE' && state
            && state.history.length > 0
            && mp.yourColor !== state.sideToMove
            && !mp.takebackRequestedByYou
            && !mp.takebackRequestedByOpponent;
    }

    function renderBoard() {
        const legalTargets = new Map();
        if (selected) {
            for (const move of state.legalMoves) {
                if (move.fromRow === selected.row && move.fromCol === selected.col) {
                    legalTargets.set(key(move.toRow, move.toCol), move);
                }
            }
        }
        const last = state.lastMove;
        const checkSquare = state.inCheck ? findKing(state.sideToMove) : null;
        const flippedNow = isFlipped();

        for (let row = 0; row < 8; row++) {
            for (let col = 0; col < 8; col++) {
                const square = squares.get(key(row, col));
                const displayRow = flippedNow ? 7 - row : row;
                const displayCol = flippedNow ? 7 - col : col;
                square.style.gridRow = String(displayRow + 1);
                square.style.gridColumn = String(displayCol + 1);

                const piece = state.board[row][col];
                const classes = ['square', (row + col) % 2 === 0 ? 'light' : 'dark'];
                if (selected && selected.row === row && selected.col === col) {
                    classes.push('selected');
                }
                if (last && ((last.fromRow === row && last.fromCol === col)
                    || (last.toRow === row && last.toCol === col))) {
                    classes.push('last-move');
                }
                if (checkSquare && checkSquare.row === row && checkSquare.col === col) {
                    classes.push('check');
                }
                if (legalTargets.has(key(row, col))) {
                    classes.push(piece ? 'capture' : 'legal');
                }
                square.className = classes.join(' ');

                let inner = '';
                if (displayRow === 7) {
                    inner += `<span class="coord coord-file">${FILES[col]}</span>`;
                }
                if (displayCol === 0) {
                    inner += `<span class="coord coord-rank">${8 - row}</span>`;
                }
                if (piece) {
                    inner += `<span class="piece ${piece.color.toLowerCase()}" data-type="${piece.type}"`
                        + ` aria-label="${COLOR_NAMES[piece.color]} ${PIECE_NAMES[piece.type]}">`
                        + `${GLYPHS[piece.type]}</span>`;
                }
                square.innerHTML = inner;
            }
        }
    }

    function resultText(result) {
        if (result === 'DRAW') {
            return 'Ничья';
        }
        if (result === 'WHITE_WINS') {
            return 'Победа белых';
        }
        if (result === 'BLACK_WINS') {
            return 'Победа чёрных';
        }
        return '';
    }

    function resultReasonText(reason) {
        switch (reason) {
            case 'CHECKMATE':
                return 'Мат';
            case 'STALEMATE':
                return 'Пат';
            case 'RESIGNATION':
                return 'Сдача';
            case 'AGREEMENT':
                return 'По соглашению сторон';
            case 'TIMEOUT':
                return 'Время вышло';
            default:
                return '';
        }
    }

    function renderStatus() {
        let title;
        let subtitle = '';
        let tone = '';
        if (isMultiplayer() && mp) {
            if (mp.status === 'WAITING') {
                title = 'Ожидание соперника';
                subtitle = mp.visibility === 'PRIVATE'
                    ? 'Отправьте код приглашения другу'
                    : 'Партия видна в публичном лобби';
            } else if (mp.status === 'FINISHED') {
                title = resultText(mp.result);
                const reason = resultReasonText(mp.resultReason);
                let personal = '';
                if (mp.result !== 'DRAW' && mp.yourColor) {
                    const winner = mp.result === 'WHITE_WINS' ? 'WHITE' : 'BLACK';
                    personal = winner === mp.yourColor ? 'Вы победили' : 'Вы проиграли';
                }
                subtitle = [personal, reason].filter(Boolean).join(' · ');
                tone = 'over';
            } else if (state.checkmate) {
                title = 'Мат!';
                subtitle = resultText(state.result);
                tone = 'over';
            } else if (state.stalemate) {
                title = 'Пат';
                subtitle = 'Ничья';
                tone = 'over';
            } else {
                const myTurn = mp.yourColor === state.sideToMove;
                title = myTurn ? 'Ваш ход' : 'Ход соперника';
                if (state.inCheck) {
                    subtitle = 'Шах!';
                    tone = 'check';
                }
            }
        } else if (state.checkmate) {
            const winner = state.sideToMove === 'WHITE' ? 'BLACK' : 'WHITE';
            title = 'Мат!';
            subtitle = `Победа: ${COLOR_NAMES[winner].toLowerCase()}`;
            tone = 'over';
        } else if (state.stalemate) {
            title = 'Пат';
            subtitle = 'Ничья';
            tone = 'over';
        } else {
            title = `Ход ${COLOR_NAMES[state.sideToMove].toLowerCase()}`;
            if (state.inCheck) {
                subtitle = 'Шах!';
                tone = 'check';
            }
        }
        statusEl.className = 'status-card' + (tone ? ' ' + tone : '');
        statusEl.innerHTML = `
            <span class="turn-dot ${state.sideToMove.toLowerCase()}"></span>
            <div class="status-text">
                <div class="status-title">${title}</div>
                ${subtitle ? `<div class="status-subtitle">${subtitle}</div>` : ''}
            </div>`;
    }

    function renderMoves() {
        const history = state.history;
        if (!history.length) {
            movesEl.innerHTML = '<div class="moves-empty">Ходов пока нет</div>';
            return;
        }
        let html = '';
        for (let i = 0; i < history.length; i += 2) {
            const white = history[i];
            const black = history[i + 1];
            const whiteCurrent = i === history.length - 1;
            const blackCurrent = i + 1 === history.length - 1;
            html += `<div class="move-row">
                <span class="move-num">${i / 2 + 1}.</span>
                <span class="move-san${whiteCurrent ? ' current' : ''}">${white.san}</span>
                <span class="move-san${blackCurrent ? ' current' : ''}">${black ? black.san : ''}</span>
            </div>`;
        }
        movesEl.innerHTML = html;
        movesEl.scrollTop = movesEl.scrollHeight;
    }

    function sumValues(pieces) {
        return pieces.reduce((total, piece) => total + (VALUES[piece.type] || 0), 0);
    }

    function sortCaptured(pieces) {
        return [...pieces].sort((a, b) => (VALUES[b.type] || 0) - (VALUES[a.type] || 0));
    }

    function fillStrip(strip, color, captured, advantage, name, connected, clockMs) {
        const glyphs = sortCaptured(captured)
            .map(piece => `<span class="captured-piece ${piece.color.toLowerCase()}">${GLYPHS[piece.type]}</span>`)
            .join('');
        const statusDot = connected === null || connected === undefined
            ? ''
            : `<span class="conn-dot ${connected ? 'online' : 'offline'}" title="${connected ? 'В сети' : 'Не в сети'}"></span>`;
        const clockHtml = clockMs === null || clockMs === undefined
            ? ''
            : `<span class="clock" id="clock-${color.toLowerCase()}">${formatClock(clockMs)}</span>`;
        strip.innerHTML = `
            <span class="player-dot ${color.toLowerCase()}"></span>
            <span class="player-name">${escapeHtml(name)}</span>
            ${statusDot}
            <span class="captured">${glyphs}</span>
            ${advantage > 0 ? `<span class="advantage">+${advantage}</span>` : ''}
            ${clockHtml}`;
    }

    function renderCaptured() {
        const flippedNow = isFlipped();
        const topColor = flippedNow ? 'WHITE' : 'BLACK';
        const bottomColor = flippedNow ? 'BLACK' : 'WHITE';
        const capturedBy = { WHITE: state.capturedByWhite, BLACK: state.capturedByBlack };
        const diff = sumValues(state.capturedByWhite) - sumValues(state.capturedByBlack);
        if (isMultiplayer() && mp) {
            const names = {
                WHITE: mp.whitePlayer || 'Белые',
                BLACK: mp.blackPlayer || 'Ожидание соперника…'
            };
            const connected = {
                WHITE: mp.whiteConnected,
                BLACK: mp.blackConnected
            };
            const clock = currentClock();
            const timed = Boolean(mp.timeControl && mp.timeControl.initialSeconds);
            const times = timed && clock
                ? { WHITE: clock.white, BLACK: clock.black }
                : { WHITE: null, BLACK: null };
            fillStrip(stripTop, topColor, capturedBy[topColor], topColor === 'WHITE' ? diff : -diff,
                names[topColor], connected[topColor], times[topColor]);
            fillStrip(stripBottom, bottomColor, capturedBy[bottomColor], bottomColor === 'WHITE' ? diff : -diff,
                names[bottomColor], connected[bottomColor], times[bottomColor]);
            updateClockDisplay();
        } else {
            fillStrip(stripTop, topColor, capturedBy[topColor], topColor === 'WHITE' ? diff : -diff,
                COLOR_NAMES[topColor], null);
            fillStrip(stripBottom, bottomColor, capturedBy[bottomColor], bottomColor === 'WHITE' ? diff : -diff,
                COLOR_NAMES[bottomColor], null);
        }
    }

    function renderPromotion() {
        if (!pendingPromotion) {
            promotionEl.hidden = true;
            return;
        }
        const color = pendingPromotion.color.toLowerCase();
        promotionChoicesEl.innerHTML = PROMOTION_CHOICES.map(type =>
            `<button type="button" class="promotion-choice" data-promotion="${type}" title="${PIECE_NAMES[type]}">`
            + `<span class="piece ${color}">${GLYPHS[type]}</span></button>`).join('');
        promotionEl.hidden = false;
    }

    function renderMpCard() {
        if (!isMultiplayer() || !mp) {
            mpCard.hidden = true;
            return;
        }
        mpCard.hidden = false;
        const visibilityLabel = mp.visibility === 'PRIVATE' ? 'Приватная' : 'Публичная';
        const statusLabel = mp.status === 'WAITING'
            ? 'Ожидание соперника'
            : mp.status === 'ACTIVE' ? 'Идёт игра' : 'Завершена';
        const codeBlock = mp.visibility === 'PRIVATE' && mp.joinCode
            ? `<div class="mp-code-row">
                    <span class="mp-label">Код приглашения</span>
                    <code class="mp-code" id="mp-code-value">${mp.joinCode}</code>
                    <button type="button" class="btn btn-small" data-action="copy-code">Копировать</button>
               </div>`
            : '';
        const colorLabel = mp.yourColor === 'WHITE' ? 'Вы играете белыми'
            : mp.yourColor === 'BLACK' ? 'Вы играете чёрными' : '';
        const timeLabel = mp.timeControl && mp.timeControl.initialSeconds
            ? `${timeCategoryLabel(mp.timeControl)} · ${formatTimeControl(mp.timeControl)}`
            : 'Без времени';
        mpInfo.innerHTML = `
            <div class="mp-title">${escapeHtml(mp.name)}</div>
            <div class="mp-meta">
                <span class="badge">${visibilityLabel}</span>
                <span class="badge">${statusLabel}</span>
                <span class="badge">${timeLabel}</span>
                ${colorLabel ? `<span class="badge">${colorLabel}</span>` : ''}
            </div>
            ${codeBlock}`;

        const buttons = [];
        if (mp.status === 'ACTIVE') {
            if (mp.takebackRequestedByOpponent) {
                buttons.push('<button type="button" class="btn btn-primary" data-action="takeback-accept">Принять возврат</button>');
                buttons.push('<button type="button" class="btn" data-action="takeback-decline">Отклонить</button>');
            } else if (mp.takebackRequestedByYou) {
                buttons.push('<span class="mp-note">Вы запросили возврат хода</span>');
            }
            if (!mp.takebackRequestedByOpponent) {
                if (mp.drawOfferedByOpponent) {
                    buttons.push('<button type="button" class="btn btn-primary" data-action="draw-accept">Принять ничью</button>');
                    buttons.push('<button type="button" class="btn" data-action="draw-decline">Отклонить</button>');
                } else if (mp.drawOfferedByYou) {
                    buttons.push('<span class="mp-note">Вы предложили ничью</span>');
                } else {
                    buttons.push('<button type="button" class="btn" data-action="draw-offer">Предложить ничью</button>');
                }
            }
            buttons.push('<button type="button" class="btn btn-danger" data-action="resign">Сдаться</button>');
        } else if (mp.status === 'FINISHED') {
            if (mp.rematchRequestedByOpponent) {
                buttons.push('<button type="button" class="btn btn-primary" data-action="rematch">Принять реванш</button>');
            } else if (mp.rematchRequestedByYou) {
                buttons.push('<span class="mp-note">Вы запросили реванш</span>');
            } else {
                buttons.push('<button type="button" class="btn btn-primary" data-action="rematch">Реванш</button>');
            }
        } else if (mp.status === 'WAITING') {
            buttons.push('<span class="mp-note">Соперник ещё не присоединился</span>');
        }
        mpActionsList.innerHTML = buttons.join('');
    }

    function escapeHtml(text) {
        return String(text)
            .replaceAll('&', '&amp;')
            .replaceAll('<', '&lt;')
            .replaceAll('>', '&gt;')
            .replaceAll('"', '&quot;');
    }

    function formatClock(ms) {
        const total = Math.max(0, Math.ceil(ms / 1000));
        const minutes = Math.floor(total / 60);
        const seconds = total % 60;
        return `${minutes}:${String(seconds).padStart(2, '0')}`;
    }

    function formatTimeControl(tc) {
        if (!tc || !tc.initialSeconds) {
            return 'Без времени';
        }
        const minutes = Math.floor(tc.initialSeconds / 60);
        const seconds = tc.initialSeconds % 60;
        const base = seconds === 0 ? `${minutes}` : `${minutes}:${String(seconds).padStart(2, '0')}`;
        return tc.incrementSeconds > 0 ? `${base}+${tc.incrementSeconds}` : base;
    }

    function timeCategoryLabel(tc) {
        if (!tc || !tc.initialSeconds) {
            return TIME_CATEGORY_NAMES.UNLIMITED;
        }
        const category = tc.initialSeconds < 180 ? 'BULLET'
            : tc.initialSeconds < 600 ? 'BLITZ'
            : tc.initialSeconds < 1800 ? 'RAPID' : 'CLASSICAL';
        return TIME_CATEGORY_NAMES[category];
    }

    function currentClock() {
        if (!mp || !mp.clock) {
            return null;
        }
        const clock = mp.clock;
        const now = Date.now() + clockOffsetMs;
        let white = clock.whiteMs;
        let black = clock.blackMs;
        if (clock.running && clock.activeColor) {
            const elapsed = Math.max(0, now - clock.serverTime);
            if (clock.activeColor === 'WHITE') {
                white = Math.max(0, white - elapsed);
            } else {
                black = Math.max(0, black - elapsed);
            }
        }
        return { white, black, activeColor: clock.activeColor, running: clock.running };
    }

    function updateClockDisplay() {
        if (!isMultiplayer() || !mp || !mp.clock || !mp.timeControl || !mp.timeControl.initialSeconds) {
            return;
        }
        const clock = currentClock();
        if (!clock) {
            return;
        }
        const whiteEl = document.getElementById('clock-white');
        const blackEl = document.getElementById('clock-black');
        if (whiteEl) {
            whiteEl.textContent = formatClock(clock.white);
            whiteEl.classList.toggle('active', clock.running && clock.activeColor === 'WHITE');
            whiteEl.classList.toggle('low', clock.white <= 20000);
        }
        if (blackEl) {
            blackEl.textContent = formatClock(clock.black);
            blackEl.classList.toggle('active', clock.running && clock.activeColor === 'BLACK');
            blackEl.classList.toggle('low', clock.black <= 20000);
        }
    }

    function startClockTicker() {
        stopClockTicker();
        clockTimer = setInterval(updateClockDisplay, 200);
    }

    function stopClockTicker() {
        if (clockTimer) {
            clearInterval(clockTimer);
            clockTimer = null;
        }
    }

    function render() {
        const inLobby = isMultiplayer() && view === 'lobby';
        gameView.hidden = inLobby;
        lobbyView.hidden = !inLobby;
        localActions.hidden = isMultiplayer();
        mpActions.hidden = !isMultiplayer();
        mpTakebackBtn.hidden = inLobby;
        modeLocalBtn.classList.toggle('active', !isMultiplayer());
        modeMpBtn.classList.toggle('active', isMultiplayer());
        modeLocalBtn.setAttribute('aria-selected', String(!isMultiplayer()));
        modeMpBtn.setAttribute('aria-selected', String(isMultiplayer()));

        if (inLobby) {
            renderLobby();
            return;
        }
        if (!state) {
            return;
        }
        renderBoard();
        renderStatus();
        renderMoves();
        renderCaptured();
        renderPromotion();
        renderMpCard();
        undoBtn.disabled = busy || state.history.length === 0;
        newBtn.disabled = busy;
        flipBtn.disabled = busy;
        mpFlipBtn.disabled = busy;
        mpTakebackBtn.disabled = busy || !canRequestTakeback();
        hintEl.textContent = isMultiplayer()
            ? 'Ходите фигурами своего цвета. Кликните по фигуре, затем по клетке.'
            : 'Кликните по фигуре, затем по клетке для хода. Фигуры можно перетаскивать.';
    }

    function renderLobby() {
        renderResumeCard();
        if (!lobbyGames.length) {
            lobbyListEl.innerHTML = '<div class="moves-empty">Публичных партий пока нет</div>';
            return;
        }
        lobbyListEl.innerHTML = lobbyGames.map(game => {
            const statusLabel = game.status === 'WAITING' ? 'Ждёт соперника' : 'Идёт игра';
            const players = game.blackPlayer
                ? `${escapeHtml(game.whitePlayer)} — ${escapeHtml(game.blackPlayer)}`
                : `${escapeHtml(game.whitePlayer)} — ?`;
            return `<div class="lobby-item">
                <div class="lobby-item-main">
                    <div class="lobby-item-title">${escapeHtml(game.name)}</div>
                    <div class="lobby-item-meta">${players} · ${formatTimeControl(game.timeControl)} · ходов: ${game.moveCount}</div>
                </div>
                <div class="lobby-item-side">
                    <span class="badge ${game.status === 'WAITING' ? 'badge-wait' : 'badge-live'}">${statusLabel}</span>
                    <button type="button" class="btn btn-small" data-join-game="${game.id}">Войти</button>
                </div>
            </div>`;
        }).join('');
    }

    function renderResumeCard() {
        const lastGameId = localStorage.getItem(LAST_GAME_KEY);
        const token = lastGameId ? getToken(lastGameId) : null;
        if (!lastGameId || !token) {
            resumeCard.hidden = true;
            return;
        }
        resumeCard.hidden = false;
        resumeInfo.textContent = `Партия ${lastGameId}`;
    }

    function showToast(message) {
        toastEl.textContent = message;
        toastEl.classList.add('visible');
        clearTimeout(toastTimer);
        toastTimer = setTimeout(() => toastEl.classList.remove('visible'), 3000);
    }

    async function submitMove(fromRow, fromCol, toRow, toCol, promotion) {
        if (busy) {
            return;
        }
        if (isMultiplayer()) {
            await mpMove(fromRow, fromCol, toRow, toCol, promotion);
            return;
        }
        busy = true;
        try {
            const response = await fetch(`${API}/move`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ fromRow, fromCol, toRow, toCol, promotion: promotion || null })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok) {
                throw new Error(data.error || 'Не удалось выполнить ход');
            }
            state = data;
            selected = null;
            pendingPromotion = null;
        } catch (error) {
            showToast(error.message);
            pendingPromotion = null;
            await refreshState();
        } finally {
            busy = false;
            render();
        }
    }

    async function mpMove(fromRow, fromCol, toRow, toCol, promotion) {
        if (!mp || !mpToken) {
            return;
        }
        busy = true;
        try {
            const response = await fetch(`${MP_API}/games/${mp.id}/move`, {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    'X-Player-Token': mpToken
                },
                body: JSON.stringify({ fromRow, fromCol, toRow, toCol, promotion: promotion || null })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok) {
                throw new Error(data.error || 'Не удалось выполнить ход');
            }
            applyMpView(data);
            selected = null;
            pendingPromotion = null;
        } catch (error) {
            showToast(error.message);
            pendingPromotion = null;
            await refreshMpState();
        } finally {
            busy = false;
            render();
        }
    }

    async function mpAction(action) {
        if (!mp || !mpToken || busy) {
            return;
        }
        busy = true;
        try {
            const response = await fetch(`${MP_API}/games/${mp.id}/${action}`, {
                method: 'POST',
                headers: { 'X-Player-Token': mpToken }
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok) {
                throw new Error(data.error || 'Ошибка запроса');
            }
            applyMpView(data);
        } catch (error) {
            showToast(error.message);
            await refreshMpState();
        } finally {
            busy = false;
            render();
        }
    }

    async function postAction(path) {
        if (busy) {
            return;
        }
        busy = true;
        try {
            const response = await fetch(`${API}${path}`, { method: 'POST' });
            const data = await response.json().catch(() => ({}));
            if (!response.ok) {
                throw new Error(data.error || 'Ошибка запроса');
            }
            state = data;
            selected = null;
            pendingPromotion = null;
        } catch (error) {
            showToast(error.message);
        } finally {
            busy = false;
            render();
        }
    }

    async function refreshState() {
        try {
            const response = await fetch(API);
            if (response.ok) {
                state = await response.json();
            }
        } catch (error) {
            // keep the last known state when the server is unreachable
        }
    }

    async function refreshMpState() {
        if (!mp || !mpToken) {
            return;
        }
        try {
            const response = await fetch(`${MP_API}/games/${mp.id}`, {
                headers: { 'X-Player-Token': mpToken }
            });
            if (response.ok) {
                applyMpView(await response.json());
            }
        } catch (error) {
            // keep the last known state when the server is unreachable
        }
    }

    async function loadState() {
        try {
            const response = await fetch(API);
            if (!response.ok) {
                throw new Error('Не удалось загрузить партию');
            }
            state = await response.json();
            render();
        } catch (error) {
            showToast(error.message);
            statusEl.innerHTML = '<div class="status-title">Ошибка загрузки</div>';
        }
    }

    function applyMpView(next) {
        const previousColor = mp ? mp.yourColor : null;
        mp = next;
        state = next.game;
        if (next.clock && next.clock.serverTime) {
            clockOffsetMs = next.clock.serverTime - Date.now();
        }
        if (next.yourColor && next.yourColor !== previousColor) {
            mpFlipped = next.yourColor === 'BLACK';
        }
        if (next.joinCode) {
            saveCode(next.joinCode, next.id);
        }
        if (next.timeControl && next.timeControl.initialSeconds) {
            startClockTicker();
        } else {
            stopClockTicker();
        }
    }

    function handleSquareClick(row, col) {
        if (!canInteract()) {
            return;
        }
        const piece = state.board[row][col];
        if (selected) {
            const move = findLegalMove(selected.row, selected.col, row, col);
            if (move) {
                if (needsPromotion(move)) {
                    pendingPromotion = {
                        fromRow: move.fromRow,
                        fromCol: move.fromCol,
                        toRow: move.toRow,
                        toCol: move.toCol,
                        color: state.sideToMove
                    };
                    render();
                    return;
                }
                submitMove(move.fromRow, move.fromCol, move.toRow, move.toCol, null);
                return;
            }
        }
        if (piece && piece.color === state.sideToMove) {
            selected = selected && selected.row === row && selected.col === col ? null : { row, col };
            render();
        } else if (selected) {
            selected = null;
            render();
        }
    }

    boardEl.addEventListener('click', event => {
        if (suppressClick) {
            suppressClick = false;
            return;
        }
        const square = event.target.closest('.square');
        if (!square) {
            return;
        }
        handleSquareClick(Number(square.dataset.row), Number(square.dataset.col));
    });

    function squareAtPoint(x, y) {
        const element = document.elementFromPoint(x, y);
        return element ? element.closest('.square') : null;
    }

    function clearDragOver() {
        document.querySelectorAll('.square.drag-over').forEach(el => el.classList.remove('drag-over'));
    }

    function startDrag(event) {
        if (event.button !== 0 && event.pointerType === 'mouse') {
            return;
        }
        if (!canInteract()) {
            return;
        }
        const square = event.target.closest('.square');
        if (!square) {
            return;
        }
        const row = Number(square.dataset.row);
        const col = Number(square.dataset.col);
        const piece = state.board[row][col];
        if (!piece || piece.color !== state.sideToMove) {
            return;
        }
        drag = {
            pointerId: event.pointerId,
            fromRow: row,
            fromCol: col,
            startX: event.clientX,
            startY: event.clientY,
            active: false,
            ghost: null,
            offsetX: 0,
            offsetY: 0
        };
    }

    function moveDrag(event) {
        if (!drag || event.pointerId !== drag.pointerId) {
            return;
        }
        if (!drag.active) {
            if (Math.hypot(event.clientX - drag.startX, event.clientY - drag.startY) < 6) {
                return;
            }
            drag.active = true;
            boardEl.setPointerCapture(event.pointerId);
            selected = { row: drag.fromRow, col: drag.fromCol };
            render();
            const pieceEl = squares.get(key(drag.fromRow, drag.fromCol)).querySelector('.piece');
            if (pieceEl) {
                const rect = pieceEl.getBoundingClientRect();
                drag.offsetX = drag.startX - rect.left;
                drag.offsetY = drag.startY - rect.top;
                drag.ghost = pieceEl.cloneNode(true);
                drag.ghost.classList.add('drag-ghost');
                drag.ghost.style.width = rect.width + 'px';
                drag.ghost.style.height = rect.height + 'px';
                drag.ghost.style.fontSize = getComputedStyle(pieceEl).fontSize;
                document.body.appendChild(drag.ghost);
                pieceEl.classList.add('dragging');
            }
        }
        event.preventDefault();
        if (drag.ghost) {
            drag.ghost.style.left = (event.clientX - drag.offsetX) + 'px';
            drag.ghost.style.top = (event.clientY - drag.offsetY) + 'px';
        }
        clearDragOver();
        const target = squareAtPoint(event.clientX, event.clientY);
        if (target) {
            const row = Number(target.dataset.row);
            const col = Number(target.dataset.col);
            if (findLegalMove(drag.fromRow, drag.fromCol, row, col)) {
                target.classList.add('drag-over');
            }
        }
    }

    function endDrag(event) {
        if (!drag || event.pointerId !== drag.pointerId) {
            return;
        }
        const current = drag;
        drag = null;
        if (boardEl.hasPointerCapture(event.pointerId)) {
            boardEl.releasePointerCapture(event.pointerId);
        }
        if (current.ghost) {
            current.ghost.remove();
        }
        clearDragOver();
        if (!current.active) {
            return;
        }
        suppressClick = true;
        setTimeout(() => {
            suppressClick = false;
        }, 0);
        const target = squareAtPoint(event.clientX, event.clientY);
        if (target) {
            const row = Number(target.dataset.row);
            const col = Number(target.dataset.col);
            const move = findLegalMove(current.fromRow, current.fromCol, row, col);
            if (move) {
                if (needsPromotion(move)) {
                    pendingPromotion = {
                        fromRow: move.fromRow,
                        fromCol: move.fromCol,
                        toRow: move.toRow,
                        toCol: move.toCol,
                        color: state.sideToMove
                    };
                    render();
                } else {
                    submitMove(move.fromRow, move.fromCol, move.toRow, move.toCol, null);
                }
                return;
            }
        }
        render();
    }

    boardEl.addEventListener('pointerdown', startDrag);
    boardEl.addEventListener('pointermove', moveDrag);
    boardEl.addEventListener('pointerup', endDrag);
    boardEl.addEventListener('pointercancel', endDrag);

    promotionChoicesEl.addEventListener('click', event => {
        const button = event.target.closest('[data-promotion]');
        if (!button || !pendingPromotion) {
            return;
        }
        const { fromRow, fromCol, toRow, toCol } = pendingPromotion;
        submitMove(fromRow, fromCol, toRow, toCol, button.dataset.promotion);
    });

    promotionCancelEl.addEventListener('click', () => {
        pendingPromotion = null;
        render();
    });

    undoBtn.addEventListener('click', () => postAction('/undo'));
    newBtn.addEventListener('click', () => postAction('/new'));
    mpTakebackBtn.addEventListener('click', () => mpAction('takeback/request'));
    flipBtn.addEventListener('click', () => {
        flipped = !flipped;
        localStorage.setItem('chess.flipped', flipped ? '1' : '0');
        render();
    });
    mpFlipBtn.addEventListener('click', () => {
        mpFlipped = !mpFlipped;
        render();
    });

    mpActionsList.addEventListener('click', event => {
        const button = event.target.closest('[data-action]');
        if (!button) {
            return;
        }
        const action = button.dataset.action;
        if (action === 'copy-code') {
            const code = mp && mp.joinCode;
            if (code && navigator.clipboard) {
                navigator.clipboard.writeText(code).then(() => showToast('Код скопирован')).catch(() => {});
            }
            return;
        }
        if (action === 'resign') {
            if (window.confirm('Сдаться и завершить партию?')) {
                mpAction('resign');
            }
            return;
        }
        if (action === 'draw-offer') {
            mpAction('draw/offer');
        } else if (action === 'draw-accept') {
            mpAction('draw/accept');
        } else if (action === 'draw-decline') {
            mpAction('draw/decline');
        } else if (action === 'takeback-accept') {
            mpAction('takeback/accept');
        } else if (action === 'takeback-decline') {
            mpAction('takeback/decline');
        } else if (action === 'rematch') {
            mpAction('rematch');
        }
    });

    lobbyListEl.addEventListener('click', event => {
        const button = event.target.closest('[data-join-game]');
        if (!button) {
            return;
        }
        joinPublicGame(button.dataset.joinGame);
    });

    document.addEventListener('keydown', event => {
        if (event.key !== 'Escape') {
            return;
        }
        if (pendingPromotion) {
            pendingPromotion = null;
            render();
        } else if (selected) {
            selected = null;
            render();
        }
    });

    // ---------- Multiplayer networking ----------

    function closeMpSocket() {
        clearTimeout(mpReconnectTimer);
        mpReconnectTimer = null;
        mpSocketGameId = null;
        if (mpSocket) {
            const socket = mpSocket;
            mpSocket = null;
            socket.onclose = null;
            socket.onmessage = null;
            socket.onerror = null;
            socket.close();
        }
    }

    function connectMpSocket(gameId, token) {
        closeMpSocket();
        mpSocketGameId = gameId;
        const protocol = location.protocol === 'https:' ? 'wss://' : 'ws://';
        const url = `${protocol}${location.host}/ws/multiplayer?gameId=${encodeURIComponent(gameId)}`
            + `&token=${encodeURIComponent(token)}`;
        const socket = new WebSocket(url);
        mpSocket = socket;
        socket.onmessage = event => {
            let message;
            try {
                message = JSON.parse(event.data);
            } catch (error) {
                return;
            }
            if (message.type === 'state' && message.game && mp && message.game.id === mp.id) {
                applyMpView(message.game);
                render();
            } else if (message.type === 'error') {
                showToast(message.message || 'Ошибка');
            }
        };
        socket.onclose = () => {
            if (mpSocket !== socket) {
                return;
            }
            mpSocket = null;
            if (isMultiplayer() && view === 'game' && mp && mp.id === gameId) {
                mpReconnectTimer = setTimeout(() => {
                    if (isMultiplayer() && view === 'game' && mp && mp.id === gameId) {
                        connectMpSocket(gameId, token);
                        refreshMpState().then(render);
                    }
                }, 2000);
            }
        };
        socket.onerror = () => {
            // onclose handles reconnection
        };
    }

    function closeLobbySocket() {
        clearTimeout(lobbyReconnectTimer);
        lobbyReconnectTimer = null;
        if (lobbySocket) {
            const socket = lobbySocket;
            lobbySocket = null;
            socket.onclose = null;
            socket.onmessage = null;
            socket.onerror = null;
            socket.close();
        }
    }

    function connectLobbySocket() {
        closeLobbySocket();
        const protocol = location.protocol === 'https:' ? 'wss://' : 'ws://';
        const socket = new WebSocket(`${protocol}${location.host}/ws/lobby`);
        lobbySocket = socket;
        socket.onmessage = event => {
            let message;
            try {
                message = JSON.parse(event.data);
            } catch (error) {
                return;
            }
            if (message.type === 'lobby' && Array.isArray(message.games)) {
                lobbyGames = message.games;
                if (isMultiplayer() && view === 'lobby') {
                    renderLobby();
                }
            }
        };
        socket.onclose = () => {
            if (lobbySocket !== socket) {
                return;
            }
            lobbySocket = null;
            if (isMultiplayer() && view === 'lobby') {
                lobbyReconnectTimer = setTimeout(() => {
                    if (isMultiplayer() && view === 'lobby') {
                        connectLobbySocket();
                    }
                }, 2000);
            }
        };
        socket.onerror = () => {
            // onclose handles reconnection
        };
    }

    async function fetchLobby() {
        try {
            const response = await fetch(`${MP_API}/games`);
            if (response.ok) {
                lobbyGames = await response.json();
                if (isMultiplayer() && view === 'lobby') {
                    renderLobby();
                }
            }
        } catch (error) {
            // ignore, websocket will retry
        }
    }

    function setHash(hash) {
        if (hash) {
            history.replaceState(null, '', hash);
        } else {
            history.replaceState(null, '', location.pathname + location.search);
        }
    }

    function enterLocalMode() {
        closeMpSocket();
        closeLobbySocket();
        stopClockTicker();
        mode = 'local';
        view = 'game';
        mp = null;
        mpToken = null;
        selected = null;
        pendingPromotion = null;
        setHash('');
        render();
        loadState();
    }

    function enterLobby() {
        closeMpSocket();
        stopClockTicker();
        mode = 'multiplayer';
        view = 'lobby';
        mp = null;
        mpToken = null;
        state = null;
        selected = null;
        pendingPromotion = null;
        setHash('#lobby');
        render();
        connectLobbySocket();
        fetchLobby();
    }

    async function enterMpGame(gameId, token, initialView) {
        closeLobbySocket();
        mode = 'multiplayer';
        view = 'game';
        mpToken = token;
        saveToken(gameId, token);
        localStorage.setItem(LAST_GAME_KEY, gameId);
        setHash(`#game/${gameId}`);
        selected = null;
        pendingPromotion = null;
        if (initialView) {
            applyMpView(initialView);
            render();
        } else {
            try {
                const response = await fetch(`${MP_API}/games/${gameId}`, {
                    headers: { 'X-Player-Token': token }
                });
                if (!response.ok) {
                    throw new Error('Не удалось загрузить партию');
                }
                applyMpView(await response.json());
                render();
            } catch (error) {
                showToast(error.message);
                enterLobby();
                return;
            }
        }
        connectMpSocket(gameId, token);
    }

    function readTimeControl() {
        const selected = document.querySelector('input[name="time-preset"]:checked');
        const value = selected ? selected.value : '0+0';
        if (value === 'custom') {
            const minutes = Number(timeMinutesInput.value);
            const increment = Number(timeIncrementInput.value);
            if (!Number.isFinite(minutes) || minutes < 1 || minutes > 120) {
                showToast('Минуты должны быть от 1 до 120');
                return null;
            }
            if (!Number.isFinite(increment) || increment < 0 || increment > 60) {
                showToast('Инкремент должен быть от 0 до 60 секунд');
                return null;
            }
            return { initialSeconds: Math.round(minutes * 60), incrementSeconds: Math.round(increment) };
        }
        const [initial, increment] = value.split('+').map(Number);
        return { initialSeconds: initial, incrementSeconds: increment };
    }

    function syncTimePresetUi() {
        const selected = document.querySelector('input[name="time-preset"]:checked');
        const isCustom = selected && selected.value === 'custom';
        timeCustomEl.hidden = !isCustom;
        if (selected) {
            localStorage.setItem(TIME_PRESET_KEY, selected.value);
        }
    }

    async function createGame() {
        if (busy) {
            return;
        }
        const visibility = document.querySelector('input[name="visibility"]:checked').value;
        const playerName = getPlayerName();
        localStorage.setItem(PLAYER_NAME_KEY, playerName);
        const timeControl = readTimeControl();
        if (!timeControl) {
            return;
        }
        busy = true;
        try {
            const response = await fetch(`${MP_API}/games`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    name: gameNameInput.value.trim(),
                    visibility,
                    playerName,
                    initialSeconds: timeControl.initialSeconds,
                    incrementSeconds: timeControl.incrementSeconds
                })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok) {
                throw new Error(data.error || 'Не удалось создать партию');
            }
            gameNameInput.value = '';
            await enterMpGame(data.game.id, data.token, data.game);
        } catch (error) {
            showToast(error.message);
        } finally {
            busy = false;
        }
    }

    async function joinPublicGame(gameId) {
        if (busy) {
            return;
        }
        const playerName = getPlayerName();
        localStorage.setItem(PLAYER_NAME_KEY, playerName);
        const token = getToken(gameId);
        busy = true;
        try {
            const headers = { 'Content-Type': 'application/json' };
            if (token) {
                headers['X-Player-Token'] = token;
            }
            const response = await fetch(`${MP_API}/games/${gameId}/join`, {
                method: 'POST',
                headers,
                body: JSON.stringify({ playerName })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok) {
                throw new Error(data.error || 'Не удалось присоединиться');
            }
            await enterMpGame(data.game.id, data.token, data.game);
        } catch (error) {
            showToast(error.message);
            fetchLobby();
        } finally {
            busy = false;
        }
    }

    async function joinByCode() {
        if (busy) {
            return;
        }
        const code = joinCodeInput.value.trim().toUpperCase();
        if (!code) {
            showToast('Введите код приглашения');
            return;
        }
        const playerName = getPlayerName();
        localStorage.setItem(PLAYER_NAME_KEY, playerName);
        const knownGameId = getGameIdByCode(code);
        const token = knownGameId ? getToken(knownGameId) : null;
        busy = true;
        try {
            const headers = { 'Content-Type': 'application/json' };
            if (token) {
                headers['X-Player-Token'] = token;
            }
            const response = await fetch(`${MP_API}/join`, {
                method: 'POST',
                headers,
                body: JSON.stringify({ code, playerName })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok) {
                throw new Error(data.error || 'Не удалось присоединиться');
            }
            joinCodeInput.value = '';
            await enterMpGame(data.game.id, data.token, data.game);
        } catch (error) {
            showToast(error.message);
        } finally {
            busy = false;
        }
    }

    async function resumeLastGame() {
        const lastGameId = localStorage.getItem(LAST_GAME_KEY);
        const token = lastGameId ? getToken(lastGameId) : null;
        if (!lastGameId || !token) {
            resumeCard.hidden = true;
            return;
        }
        await enterMpGame(lastGameId, token, null);
    }

    modeLocalBtn.addEventListener('click', () => {
        if (isMultiplayer()) {
            enterLocalMode();
        }
    });
    modeMpBtn.addEventListener('click', () => {
        if (!isMultiplayer()) {
            enterLobby();
        }
    });
    mpLobbyBtn.addEventListener('click', () => enterLobby());
    timePresetsEl.addEventListener('change', syncTimePresetUi);
    createGameBtn.addEventListener('click', createGame);
    joinCodeBtn.addEventListener('click', joinByCode);
    joinCodeInput.addEventListener('keydown', event => {
        if (event.key === 'Enter') {
            joinByCode();
        }
    });
    resumeBtn.addEventListener('click', resumeLastGame);

    window.addEventListener('online', () => {
        if (isMultiplayer() && view === 'game' && mp && mpToken) {
            refreshMpState().then(render);
        }
    });

    function initFromLocation() {
        const savedName = localStorage.getItem(PLAYER_NAME_KEY);
        if (savedName) {
            playerNameInput.value = savedName;
        }
        const savedPreset = localStorage.getItem(TIME_PRESET_KEY);
        if (savedPreset) {
            const presetInput = document.querySelector(`input[name="time-preset"][value="${savedPreset}"]`);
            if (presetInput) {
                presetInput.checked = true;
            }
        }
        syncTimePresetUi();
        const hash = location.hash || '';
        if (hash === '#lobby') {
            enterLobby();
            return;
        }
        const match = hash.match(/^#game\/([A-Za-z0-9]+)$/);
        if (match) {
            const gameId = match[1];
            const token = getToken(gameId);
            if (token) {
                enterMpGame(gameId, token, null);
                return;
            }
            enterLobby();
            return;
        }
        mode = 'local';
        view = 'game';
        render();
        loadState();
    }

    initBoard();
    initFromLocation();
})();
