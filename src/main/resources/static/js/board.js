(() => {
    const units = {
        infantry: [0, 'Strength 1 · Support'],
        airborne: [2, 'Strength 1 · Airdrop'],
        tank: [1, 'Strength 2 · Support'],
        helicopter: [3, 'Strength 1 · Range 1'],
        artillery: [4, 'Strength 0 · Range 2'],
        city: [5, '25 points per turn']
    };
    const phases = {draft:'Draft units', deploy:'Deploy', orders:'Give orders', review:'Review', finished:'Game over', trained:'Complete'};
    const actions = {draft:'Finish draft', orders:'Lock orders', review:'Resolve round'};
    const descriptions = {MOVE:'Move into this hex', BOMBARD:'Bombard the enemy', SUPPORT:'Support this ally', Cancel:'Cancel'};
    const player = el('battle').dataset.player;
    const sprite = type => './images/unit' + units[type][0] + '.webp';
    const center = ({x,y}) => [50 + x*100 + (y%2)*50, 50 + y*75];
    const svg = (parent, tag, attrs) => {
        const node = document.createElementNS('http://www.w3.org/2000/svg', tag);
        for (const [k,v] of Object.entries(attrs)) node.setAttribute(k, v);
        parent.append(node);
        return node;
    };
    const button = (parent, label, cmd, param, disabled = false) => {
        const item = document.createElement('button');
        item.setAttribute('aria-label', label);
        item.disabled = disabled;
        item.onclick = () => send(cmd, param);
        parent.append(item);
        return item;
    };
    let socket, model, retry = 0, joined = false, ended = false;
    function send(cmd, param) {
        if (socket.readyState === WebSocket.OPEN && (joined || cmd === 'join')) {
            socket.send(JSON.stringify({pid:player, cmd, param}));
        }
    }
    function connect() {
        const url = new URL('./srvcom', location.href);
        url.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
        socket = new WebSocket(url);
        socket.onopen = () => {
            model = {};
            send('join');
        };
        socket.onmessage = event => {
            const update = JSON.parse(event.data);
            if (update.expired) return expired();
            objectMerger.merge(update, model);
            if (!model.boardState?.match) return;
            joined = true;
            retry = 0;
            render();
        };
        socket.onclose = () => {
            joined = false;
            if (ended) return;
            el('connection').textContent = 'Connection lost. Reconnecting…';
            setTimeout(connect, Math.min(15000, 1000 * 2 ** retry++));
        };
    }

    const cells = new Map(), pieces = new Map();
    function createCell(field) {
        const [x,y] = center(field);
        const transform = 'translate(' + x + ' ' + y + ')';
        svg(el('terrain'), 'path', {d:el('hex').getAttribute('d'),transform});
        const cell = svg(el('tiles'), 'g', {transform, 'data-hex':field.id});
        svg(cell, 'use', {href:'#hex'});
        svg(cell, 'text', {y:-26}).textContent = field.id;
        svg(cell, 'title', {});
        cell.onkeydown = event => {
            if (['Enter',' '].includes(event.key)) {
                event.preventDefault();
                cell.onclick?.();
            }
        };
        cells.set(field.id, cell);
        return cell;
    }

    function drawMap(state, active) {
        const unitsHere = Object.values(state.idToUnits);
        const troops = new Map(), cities = new Map();
        for (const u of unitsHere) (u.unitType === 'city' ? cities : troops).set(u.x + ':' + u.y, u);
        for (const field of Object.values(state.corToFields)) {
            const cell = cells.get(field.id) || createCell(field);
            const unit = troops.get(field.id), city = cities.get(field.id);
            const selectable = active && (field.selectable || unit?.selectable);
            const label = [field.id, city?.color, city?.unitType, unit?.color, unit?.unitType, unit && units[unit.unitType][1]].filter(Boolean).join(' ');
            cell.querySelector('title').textContent = label;
            cell.setAttribute('aria-label', label);
            cell.setAttribute('class', [
                field.x < 5 ? 'west' : 'east', city?.color, unit?.selected && 'selected',
                active && field.highlight && 'target', selectable && 'available',
                state.match.tutorial && selectable && 'guided'
            ].filter(Boolean).join(' '));
            if (selectable) {
                cell.setAttribute('role','button');
                cell.setAttribute('tabindex','0');
                cell.onclick = () => {
                    tone(field.selectable ? 210 : 480);
                    if (field.selectable) send('selectTargetField', field.id);
                    else send('selectUnit', unit.id);
                };
            } else {
                cell.removeAttribute('tabindex');
                cell.removeAttribute('role');
                cell.onclick = null;
            }
        }
        // Keep pieces mounted across snapshots so each move travels between hex centers.
        for (const [id, piece] of pieces) {
            if (!Object.hasOwn(state.idToUnits,id)) {
                piece.classList.add('fallen');
                setTimeout(() => piece.remove(), 350);
                pieces.delete(id);
            }
        }
        el('arrows').replaceChildren();
        el('map').classList.toggle('review', state.showCoordinates);
        for (const u of unitsHere) {
            const city = u.unitType === 'city';
            const occupied = city && troops.has(u.x + ':' + u.y);
            let piece = pieces.get(u.id);
            if (!piece) {
                piece = svg(el('pieces'), 'g', {class:'piece ' + u.color, 'data-unit':u.unitType});
                svg(piece,'ellipse',{cx:0,cy:20,rx:38,ry:14});
                svg(piece,'image',{href:sprite(u.unitType),x:-42,y:-46,width:84,height:84});
                svg(piece,'text',{x:28,y:28}).textContent = 'F';
                pieces.set(u.id, piece);
            }
            const [x,y] = center(u);
            piece.style.transform = 'translate(' + (occupied ? x-32 : x) + 'px,' + (occupied ? y-16 : y) + 'px) scale(' + (occupied ? .48 : 1) + ')';
            piece.classList.toggle('fortified', u.command?.commandType === 'F');
            if (u.command && u.command.commandType !== 'F') {
                const reverse = troops.get(u.command.x + ':' + u.command.y)?.command;
                drawArrow(x,y,u.command,reverse?.x === u.x && reverse?.y === u.y);
            }
        }
    }

    function drawArrow(x,y,command,crossing) {
        const [tx,ty] = center(command);
        const angle = Math.atan2(ty-y,tx-x) * 180/Math.PI;
        const length = Math.hypot(tx-x,ty-y)-17;
        const group = svg(el('arrows'),'g',{transform:'translate('+x+' '+y+') rotate('+angle+') translate(0 '+(crossing ? 10 : 0)+')',class:command.commandType});
        svg(group,'path',{d:'M20 -4 H'+(length-19)+' v-8 l19 12 -19 12 v-8 H20 Z'});
    }

    function drawReserves(state, hand, draft) {
        const shop = el('shop');
        shop.replaceChildren();
        for (const [type,[,description]] of Object.entries(units)) {
            const buy = state.idToButtons['buy'+type];
            if (!buy) continue;
            const item = button(shop,'Recruit '+type+' for '+buy.text,'button',buy.id,buy.hidden);
            item.innerHTML = '<img alt="" src="'+sprite(type)+'"><span>'+type+'<small>'+description+'</small></span><b>'+buy.text+'</b>';
        }
        shop.hidden = !shop.childElementCount;
        el('reserves').hidden = !draft && state.match.phase !== 'deploy';
        el('count').textContent = hand.length;
        el('hand').replaceChildren();
        if (!hand.length) el('hand').textContent = draft ? 'No units drafted' : 'All units deployed';
        for (const u of hand) {
            const label = (draft ? 'Refund ' : u.selected ? 'Deselect ' : 'Deploy ') + u.unitType;
            const card = button(el('hand'),label,'selectHandCard',u.id,!u.selectable);
            card.classList.toggle('selected', u.selected);
            card.title = label;
            card.innerHTML = '<img alt="" src="'+sprite(u.unitType)+'">';
        }
    }

    function render() {
        const {myColor, boardState:state, messagesState:messages, connectionState:connection, modalDialogState:modal} = model;
        const {phase,turn,turns,score,opponentScore,round,tutorial,solo,credits} = state.match;
        const draft = phase === 'draft', deploy = phase === 'deploy';
        const hand = Object.values(state.idToHanditems);
        const selected = [...hand,...Object.values(state.idToUnits)].find(u => u.selected);
        const done = state.idToButtons.doneButton;
        const active = tutorial || (deploy ? hand.some(u => u.selectable) : done && !done.hidden);
        const previousFocus = document.activeElement?.getAttribute('aria-label');
        const team = color => {
            const mine = color === myColor;
            return '<span>'+(mine ? 'You' : solo ? 'AI' : 'Opponent')+'</span><b>'+(mine ? score : opponentScore)+'</b>';
        };
        el('left-team').innerHTML = team('green');
        el('right-team').innerHTML = team('red');
        el('turn').textContent = 'Turn '+turn+' / '+turns;
        const board = el('battle');
        if (board.dataset.phase && (board.dataset.phase !== phase || board.dataset.round !== String(round))) {
            tone(phase === 'review' ? 165 : 530, .24);
            if (!document.body.classList.contains('reduced')) {
                el('phase').animate([{opacity:0,transform:'translateX(-10px)'},{opacity:1,transform:'none'}], 220);
            }
        }
        board.dataset.phase = phase;
        board.dataset.round = round;
        el('battle').dataset.team = myColor;
        el('connection').textContent = connection.opponentConnectionStatusIgnore || connection.opponentConnectionStatus ? '' : 'Opponent disconnected';
        el('mode').textContent = (tutorial ? 'Tutorial' : solo ? 'Play vs AI' : 'Multiplayer') + (round ? ' · Round '+round+' / 3' : '');
        el('phase').textContent = phases[phase];
        el('credits').textContent = credits.toLocaleString('en-US');
        el('budget').hidden = !draft;
        const instructions = {
            draft:'Choose units to recruit. Select a reserve to refund it. Unspent credits carry over.',
            deploy:selected ? 'Place your '+selected.unitType+' on a highlighted hex. Select it again to cancel.' : 'Select a reserve, then a highlighted hex on your side.',
            orders:selected ? 'Choose a highlighted target for your '+selected.unitType+'. Select it again to fortify.' : 'Select a unit to give it an order. Units without orders fortify.',
            review:'Both sides have revealed their orders. Resolve the round to apply them together.'
        };
        el('guide').textContent = tutorial ? messages.title : !active ? 'Waiting for your opponent…' : instructions[phase];
        el('error').textContent = messages.error || '';
        drawMap(state,active);
        drawReserves(state,hand,draft);
        el('orders').hidden = !round;
        el('report').replaceChildren();
        if (phase === 'review') {
            for (const entry of (messages.info || 'No casualties this round.').split(/(?=VICTORY|DEFEAT)/)) {
                const line = document.createElement('p');
                line.className = entry.startsWith('DEFEAT') ? 'loss' : entry.startsWith('VICTORY') ? 'gain' : '';
                line.textContent = entry.replace(/^(VICTORY|DEFEAT): /, '').replace('got destroyed while crossing by','fell crossing paths with').replace('got destroyed by','fell to').replace('got bombarded by','was bombarded by');
                el('report').append(line);
            }
        }
        el('done').hidden = !done || done.hidden;
        el('done').textContent = tutorial ? 'Done' : actions[phase] || 'Done';
        el('done').onclick = () => {
            if (draft && !tutorial && !hand.length) {
                el('skip').showModal();
                return;
            }
            send('button',done.id);
        };
        if (previousFocus && document.activeElement === document.body) {
            document.querySelector('button[aria-label="'+CSS.escape(previousFocus)+'"]')?.focus({preventScroll:true});
        }
        if (phase === 'finished' || phase === 'trained') {
            const title = score > opponentScore ? 'Victory' : score < opponentScore ? 'Defeat' : 'Draw';
            return finish(tutorial ? 'Training complete' : title, tutorial ? messages.title : 'Final score  ·  You '+score+'  /  Opponent '+opponentScore);
        }
        if (modal.show && modal.options?.length) {
            el('options').replaceChildren();
            for (const opt of modal.options) {
                const label = descriptions[opt.id] || opt.description;
                const action = button(el('options'),label,'selectModalDialog',opt.id);
                action.className = 'action';
                action.textContent = label;
            }
            el('choice').showModal();
        } else el('choice').close();
    }

    el('skip').onclose = () => {
        if (el('skip').returnValue === 'skip') send('button','doneButton');
        el('skip').returnValue = '';
    };
    el('choice').oncancel = event => { event.preventDefault(); send('selectModalDialog','Cancel'); };
    function finish(title, detail) {
        ended = true;
        el('summary').textContent = 'Grid Game One';
        el('outcome').textContent = title;
        el('detail').textContent = detail;
        el('result').showModal();
    }
    function expired() { finish('Game unavailable','This game has ended or the link has expired.'); }
    if (player) connect();
    else expired();
})();
