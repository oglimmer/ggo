// Shared controls and the menu. All artwork, type and sound run locally.
const icons = {
    cpu: '<rect x="5" y="5" width="14" height="14" rx="2"/><path d="M9 9h6v6H9zM9 2v3m6-3v3M9 19v3m6-3v3M2 9h3m-3 6h3M19 9h3m-3 6h3"/>',
    users: '<circle cx="9" cy="8" r="4"/><path d="M2 21v-2a5 5 0 0 1 5-5h4a5 5 0 0 1 5 5v2m1-17a4 4 0 0 1 0 8m2 3q3 1 3 6"/>',
    cap: '<path d="m1 9 11-5 11 5-11 5zM5 11v6q7 5 14 0v-6m3-1v6"/>',
    book: '<path d="M12 6Q8 3 2 5v15q6-2 10 1 4-3 10-1V5q-6-2-10 1v15"/>',
    play: '<path d="m6 3 14 9L6 21z"/>',
    arrow: '<path d="m9 6 6 6-6 6"/>',
    sound: '<path d="M3 9h4l5-4v14l-5-4H3zm13-1a6 6 0 0 1 0 8m3-11a10 10 0 0 1 0 14"/>',
    mute: '<path d="M3 9h4l5-4v14l-5-4H3zm13 1 5 5m0-5-5 5"/>',
    settings: '<path d="m10 2-.8 2.7-2 .9-2.6-.9-2 3.6L4.5 10v4l-1.9 1.7 2 3.6 2.6-.9 2 .9L10 22h4l.8-2.7 2-.9 2.6.9 2-3.6-1.9-1.7v-4l1.9-1.7-2-3.6-2.6.9-2-.9L14 2z"/><circle cx="12" cy="12" r="3.6"/>',
    expand: '<path d="M4 10V4h6m4 0h6v6m0 4v6h-6m-4 0H4v-6"/>',
    collapse: '<path d="M10 4v6H4m16 0h-6V4m0 16v-6h6M4 14h6v6"/>',
    close: '<path d="m5 5 14 14m0-14L5 19"/>',
    back: '<path d="m10 5-7 7 7 7M3 12h18"/>',
    coins: '<ellipse cx="12" cy="6" rx="8" ry="3"/><path d="M4 6v12a8 3 0 0 0 16 0V6M4 12a8 3 0 0 0 16 0"/>'
};
const el = id => document.getElementById(id);
function icon(name) {
    return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" stroke-linecap="round" aria-hidden="true">' + icons[name] + '</svg>';
}
document.querySelectorAll('[data-icon]').forEach(i => i.innerHTML = icon(i.dataset.icon));

let audio;
function tone(frequency, duration = .09) {
    if (!+el('volume').value || !window.AudioContext) return;
    audio ||= new AudioContext();
    const osc = audio.createOscillator(), gain = audio.createGain(), now = audio.currentTime;
    osc.type = 'triangle';
    osc.frequency.value = frequency;
    osc.frequency.exponentialRampToValueAtTime(frequency * .55, now + duration);
    gain.gain.setValueAtTime(el('volume').value / 450, now);
    gain.gain.exponentialRampToValueAtTime(.0001, now + duration);
    osc.connect(gain).connect(audio.destination);
    osc.start();
    osc.stop(now + duration);
}
function preferences() {
    document.body.classList.toggle('reduced', el('reduced').checked);
    document.body.classList.toggle('coords', el('coords').checked);
    el('sound').innerHTML = icon(+el('volume').value ? 'sound' : 'mute');
    el('sound').setAttribute('aria-pressed', !!+el('volume').value);
    localStorage.setItem('ggo.volume', el('volume').value);
    for (const id of ['reduced', 'coords']) localStorage.setItem('ggo.' + id, el(id).checked);
}
el('volume').value = localStorage.getItem('ggo.volume') ?? 40;
el('reduced').checked = (localStorage.getItem('ggo.reduced') ?? String(matchMedia('(prefers-reduced-motion: reduce)').matches)) === 'true';
el('coords').checked = localStorage.getItem('ggo.coords') === 'true';
preferences();
el('preferences').onchange = () => { preferences(); tone(440); };
el('settings').onclick = () => el('preferences').showModal();
let lastVolume = 40;
el('sound').onclick = () => {
    if (+el('volume').value) {
        lastVolume = el('volume').value;
        el('volume').value = 0;
    } else el('volume').value = lastVolume;
    preferences();
    tone(650);
};
el('fullscreen').hidden = !document.fullscreenEnabled;
el('fullscreen').onclick = () => document.fullscreenElement ? document.exitFullscreen() : document.documentElement.requestFullscreen();
document.onfullscreenchange = () => el('fullscreen').innerHTML = icon(document.fullscreenElement ? 'collapse' : 'expand');
document.addEventListener('click', event => {
    if (event.target.closest('button:not(#sound),a')) tone(390);
}, true);
document.querySelectorAll('[data-start]').forEach(button => button.onclick = async () => {
    const buttons = document.querySelectorAll('[data-start]');
    buttons.forEach(b => b.disabled = true);
    try {
        const response = await fetch('./Create' + button.dataset.start + 'Query' + (button.dataset.level ? '?level=' + button.dataset.level : ''), {cache:'no-store'});
        const game = await response.json();
        if (!game.playerId) throw Error();
        location.assign('./Board?playerId=' + encodeURIComponent(game.playerId));
    } catch {
        el('start-error').textContent = 'Could not start the game. Check your connection and try again.';
        buttons.forEach(b => b.disabled = false);
    }
});
window.addEventListener('pageshow', event => { if (event.persisted) location.reload(); });
const embers = document.querySelector('.embers');
if (embers) {
    for (let i = 0; i < 36; i++) {
        const ember = document.createElement('i');
        ember.style.cssText = 'left:' + Math.random()*100 + '%;bottom:' + Math.random()*32 + '%;animation-delay:-' + Math.random()*10 + 's';
        embers.append(ember);
    }
    const status = async () => {
        let online = false;
        try { online = (await fetch('./LandingGameQuery', {method:'HEAD',cache:'no-store'})).ok; } catch {}
        el('status').classList.toggle('offline', !online);
        el('status').lastElementChild.textContent = online ? 'Server online' : 'Server offline';
    };
    setInterval(status, 20000);
    window.addEventListener('offline', status);
    window.addEventListener('online', status);
}
