/* Runs only in permitted provider frames. Event-driven; sizing is user-controlled. */
(function () {
    if (window.__flipflixPlayback || !window.FlipflixPlayback) return;
    window.__flipflixPlayback = true;
    var video = null, lastReport = 0, fillScreen = false, sizedVideo = null, sizingStyle = null;
    var session = __FLIPFLIX_SESSION__, errorObserver = null, errorTimer = null;
    function report(value) {
        value.session = session; value.documentUrl = location.href;
        window.FlipflixPlayback.postMessage(JSON.stringify(value));
    }
    function sourceFailed(v) {
        if (v && v.played && v.played.length) return false;
        // Match terminal provider copy, not arbitrary network/ad errors or hidden markup.
        var text = document.body ? (document.body.innerText || '').toLowerCase() : '';
        return text.indexOf('no server could play this title right now') >= 0
            || text.indexOf('no playable sources found') >= 0
            || text.indexOf('no sources available for this title') >= 0;
    }
    var canResize = !!(window.CSS && CSS.supports('object-fit', 'cover'));
    function applySize(v) {
        if (sizedVideo === v && v.hasAttribute('data-flipflix-fill') === fillScreen) return;
        if (sizedVideo) sizedVideo.removeAttribute('data-flipflix-fill');
        sizedVideo = v;
        if (!fillScreen || !canResize) return;
        if (!sizingStyle) {
            sizingStyle = document.createElement('style');
            // Work on the actual video, not its iframe or the Android view. Percent sizing
            // supports the older Fire TV WebViews as well as newer dynamic viewport sizes.
            sizingStyle.textContent = 'video[data-flipflix-fill]{position:fixed!important;left:0!important;top:0!important;'
                + 'right:0!important;bottom:0!important;width:100%!important;height:100%!important;'
                + 'min-width:0!important;min-height:0!important;max-width:none!important;max-height:none!important;'
                + 'margin:0!important;padding:0!important;border:0!important;transform:none!important;'
                + 'object-fit:cover!important;object-position:center!important;}';
            (document.head || document.documentElement).appendChild(sizingStyle);
        }
        v.setAttribute('data-flipflix-fill', '');
    }
    function findVideo() {
        if (video && video.isConnected) return video;
        video = null;
        var candidates = document.querySelectorAll('video');
        for (var i = 0; i < candidates.length; i++) {
            if (!video || candidates[i].duration > video.duration) video = candidates[i];
        }
        return video;
    }
    function option(id, label, selected) { return {id: String(id), label: label, selected: !!selected}; }
    function state() {
        var v = findVideo();
        if (sourceFailed(v)) { report({available: false, error: 1001}); return; }
        if (!v) return;
        if (v.played && v.played.length && errorObserver) { errorObserver.disconnect(); errorObserver = null; }
        applySize(v);
        var subtitles = [], qualities = [], nativeTracks = v.textTracks;
        // Rift publishes real provider controls even when its HLS instance is private.
        var subButtons = document.querySelectorAll('#subtitleLanguages [data-sub]');
        if (subButtons.length) {
            Array.prototype.forEach.call(subButtons, function (b) {
                subtitles.push(option('dom:' + b.dataset.sub, b.textContent.trim(), b.classList.contains('active')));
            });
        } else {
            var selected = false;
            for (var t = 0; t < nativeTracks.length; t++) {
                var track = nativeTracks[t];
                if (track.kind !== 'subtitles' && track.kind !== 'captions') continue;
                selected = selected || track.mode === 'showing';
                subtitles.push(option(t, track.label || track.language || ('Subtitles ' + (t + 1)), track.mode === 'showing'));
            }
            subtitles.unshift(option('off', 'Off', !selected));
        }
        var qualityButtons = document.querySelectorAll('#settingsPanel [data-quality]');
        Array.prototype.forEach.call(qualityButtons, function (b) {
            qualities.push(option('dom:' + b.dataset.quality, b.textContent.trim(), b.classList.contains('active')));
        });
        var hls = window.hls;
        if (!qualities.length && hls && Array.isArray(hls.levels)) {
            qualities.push(option('auto', 'Auto', hls.autoLevelEnabled));
            hls.levels.forEach(function (level, i) { qualities.push(option(i, level.height + 'p', !hls.autoLevelEnabled && hls.currentLevel === i)); });
        }
        report({available: v.readyState > 0, playbackStarted: !!(v.played && v.played.length),
            error: v.error ? v.error.code : 0,
            seekable: v.seekable.length > 0, position: Math.round((v.currentTime || 0) * 1000),
            duration: Number.isFinite(v.duration) ? Math.round(v.duration * 1000) : 0,
            paused: v.paused, muted: v.muted || v.volume === 0, subtitles: subtitles, qualities: qualities,
            canResize: canResize, fillScreen: fillScreen && canResize});
    }
    function selectButton(selector, attribute, value) {
        var buttons = document.querySelectorAll(selector);
        for (var i = 0; i < buttons.length; i++) if (buttons[i].getAttribute(attribute) === value) { buttons[i].click(); break; }
    }
    window.FlipflixPlayback.onmessage = function (event) {
        try {
            var command = JSON.parse(event.data), v = findVideo(), value = command.value;
            if (!v) return;
            if (command.name === 'play' || (command.name === 'toggle' && v.paused)) {
                var promise = v.play(); if (promise) promise.catch(function () { state(); });
            } else if (command.name === 'pause' || command.name === 'toggle') v.pause();
            else if (command.name === 'mute') { if (v.muted || v.volume === 0) { v.muted = false; v.volume = 1; } else v.muted = true; }
            else if (command.name === 'resize' && canResize && (value === 'fill' || value === 'fit')) {
                fillScreen = value === 'fill'; applySize(v);
            }
            else if (command.name === 'seek' && v.seekable.length) {
                var target = Number(value) / 1000;
                if (Number.isFinite(target)) v.currentTime = Math.max(v.seekable.start(0), Math.min(target, v.seekable.end(v.seekable.length - 1)));
            } else if (command.name === 'subtitle') {
                if (value.indexOf('dom:') === 0) selectButton('#subtitleLanguages [data-sub]', 'data-sub', value.slice(4));
                else for (var t = 0; t < v.textTracks.length; t++) {
                    if (v.textTracks[t].kind === 'subtitles' || v.textTracks[t].kind === 'captions') v.textTracks[t].mode = String(t) === value ? 'showing' : 'disabled';
                }
            } else if (command.name === 'quality') {
                if (value.indexOf('dom:') === 0) selectButton('#settingsPanel [data-quality]', 'data-quality', value.slice(4));
                else if (window.hls) window.hls.currentLevel = value === 'auto' ? -1 : Number(value);
            }
            state();
        } catch (_) { /* An unsupported provider stays under its own playback control. */ }
    };
    ['loadedmetadata', 'playing', 'play', 'pause', 'volumechange', 'durationchange', 'seeked', 'timeupdate', 'error'].forEach(function (name) {
        document.addEventListener(name, function (event) {
            if (!event.target || event.target.tagName !== 'VIDEO') return;
            video = event.target;
            if (name === 'timeupdate' && Date.now() - lastReport < 1000) return;
            lastReport = Date.now(); state();
        }, true);
    });
    document.addEventListener('DOMContentLoaded', state, {once: true});
    if (window.MutationObserver) {
        errorObserver = new MutationObserver(function () {
            if (errorTimer !== null) return;
            errorTimer = setTimeout(function () { errorTimer = null; state(); }, 250);
        });
        errorObserver.observe(document, {subtree: true, childList: true, characterData: true, attributes: true,
            attributeFilter: ['hidden', 'style', 'class']});
    }
    state();
}());
