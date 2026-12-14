(() => {
    let game, timer, creating = false, leaving = false;
    const alert = el('lobby-error');
    async function request(url, options = {}) {
        const response = await fetch(url, {cache:'no-store',...options});
        if (!response.ok) throw Error();
        return response;
    }
    function reset() {
        game = null;
        el('lobby').hidden = false;
        el('waiting').hidden = true;
        el('copy').textContent = 'Copy invite link';
        el('host').disabled = false;
    }
    async function poll() {
        clearTimeout(timer);
        const current = game;
        try {
            if (current) {
                const response = await request('./WaitingForOtherPlayerQuery?gameId=' + encodeURIComponent(current.gameId));
                const {action} = await response.json();
                if (game !== current) return;
                if (action === 'redirect') {
                    leaving = true;
                    location.assign('./Board?playerId=' + encodeURIComponent(current.playerId));
                    return;
                }
                if (action === 'expired') {
                    reset();
                    alert.textContent = 'Your game has expired.';
                }
            } else {
                const response = await request('./LandingGameQuery');
                const html = await response.text();
                if (creating || game) return;
                if (el('matches').innerHTML !== html) el('matches').innerHTML = html;
            }
        } catch {
            alert.textContent = 'Connection interrupted. Retrying…';
        }
        timer = setTimeout(poll, current ? 1200 : 4000);
    }
    el('host').onclick = async () => {
        creating = true;
        clearTimeout(timer);
        alert.textContent = '';
        el('host').disabled = true;
        try {
            game = await (await request('./CreateGameQuery')).json();
            el('name').textContent = game.gameId;
            el('invite').value = new URL('./JoinGame?gameId=' + encodeURIComponent(game.gameId), location.href);
            el('waiting').hidden = false;
            el('lobby').hidden = true;
        } catch {
            reset();
            alert.textContent = 'Unable to create the game. Try again.';
        }
        creating = false;
        poll();
    };
    el('copy').onclick = async () => {
        try {
            await navigator.clipboard.writeText(el('invite').value);
            el('copy').textContent = 'Link copied';
        } catch {
            el('invite').select();
            el('copy').textContent = 'Copy selected link manually';
        }
    };
    function cancel() {
        if (!game || leaving) return;
        return request('./RemoveAbandonedGame', {method:'POST',body:new URLSearchParams({gameId:game.gameId}),keepalive:true});
    }
    el('cancel').onclick = async () => {
        try {
            await cancel();
            reset();
            poll();
        } catch {
            alert.textContent = 'Could not cancel this game. Try again.';
        }
    };
    window.addEventListener('pagehide', cancel);
    poll();
})();
