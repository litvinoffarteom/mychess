(() => {
    'use strict';

    const API = '/api/game';
    const GLYPHS = { KING: '♚', QUEEN: '♛', ROOK: '♜', BISHOP: '♝', KNIGHT: '♞', PAWN: '♟' };
    const PIECE_NAMES = { KING: 'Король', QUEEN: 'Ферзь', ROOK: 'Ладья', BISHOP: 'Слон', KNIGHT: 'Конь', PAWN: 'Пешка' };
    const VALUES = { QUEEN: 9, ROOK: 5, BISHOP: 3, KNIGHT: 3, PAWN: 1, KING: 0 };
    const COLOR_NAMES = { WHITE: 'Белые', BLACK: 'Чёрные' };
    const PROMOTION_CHOICES = ['QUEEN', 'ROOK', 'BISHOP', 'KNIGHT'];
    const FILES = 'abcdefgh';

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

    const squares = new Map();

    let state = null;
    let selected = null;
    let flipped = localStorage.getItem('chess.flipped') === '1';
    let pendingPromotion = null;
    let busy = false;
    let toastTimer = null;
    let drag = null;
    let suppressClick = false;

    function key(row, col) {
        return row + ',' + col;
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

        for (let row = 0; row < 8; row++) {
            for (let col = 0; col < 8; col++) {
                const square = squares.get(key(row, col));
                const displayRow = flipped ? 7 - row : row;
                const displayCol = flipped ? 7 - col : col;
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

    function renderStatus() {
        let title;
        let subtitle = '';
        let tone = '';
        if (state.checkmate) {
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

    function fillStrip(strip, color, captured, advantage) {
        const glyphs = sortCaptured(captured)
            .map(piece => `<span class="captured-piece ${piece.color.toLowerCase()}">${GLYPHS[piece.type]}</span>`)
            .join('');
        strip.innerHTML = `
            <span class="player-dot ${color.toLowerCase()}"></span>
            <span class="player-name">${COLOR_NAMES[color]}</span>
            <span class="captured">${glyphs}</span>
            ${advantage > 0 ? `<span class="advantage">+${advantage}</span>` : ''}`;
    }

    function renderCaptured() {
        const topColor = flipped ? 'WHITE' : 'BLACK';
        const bottomColor = flipped ? 'BLACK' : 'WHITE';
        const capturedBy = { WHITE: state.capturedByWhite, BLACK: state.capturedByBlack };
        const diff = sumValues(state.capturedByWhite) - sumValues(state.capturedByBlack);
        fillStrip(stripTop, topColor, capturedBy[topColor], topColor === 'WHITE' ? diff : -diff);
        fillStrip(stripBottom, bottomColor, capturedBy[bottomColor], bottomColor === 'WHITE' ? diff : -diff);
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

    function render() {
        if (!state) {
            return;
        }
        renderBoard();
        renderStatus();
        renderMoves();
        renderCaptured();
        renderPromotion();
        undoBtn.disabled = busy || state.history.length === 0;
        newBtn.disabled = busy;
        flipBtn.disabled = busy;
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

    function handleSquareClick(row, col) {
        if (busy || !state || state.gameOver || pendingPromotion) {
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
        if (busy || !state || state.gameOver || pendingPromotion) {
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
    flipBtn.addEventListener('click', () => {
        flipped = !flipped;
        localStorage.setItem('chess.flipped', flipped ? '1' : '0');
        render();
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

    initBoard();
    loadState();
})();
