/* TSG Wrapped - story slides and summary card. Data comes from the page (#wr-data, #wr-t). */
(function () {
    "use strict";

    var app = document.getElementById("wr-app");
    if (!app) return;
    var T = readJson("wr-t") || {};
    var D = readJson("wr-data");
    var STATE = app.dataset.state;
    var YEAR = parseInt(app.dataset.year, 10);
    var LANG = app.dataset.lang === "pl" ? "pl" : "en";
    var LOCALE = LANG === "pl" ? "pl-PL" : "en-GB";
    var AVATAR = app.dataset.avatar;
    var AVATAR_V = app.dataset.avatarV || "";
    var SLIDE_MS = 7000;

    var MODE_NAMES = { 0: "osu!", 1: "osu!taiko", 2: "osu!catch", 3: "osu!mania", 4: "osu! RX", 5: "osu!taiko RX", 6: "osu!catch RX", 8: "osu! AP" };
    var MOD_COLORS = {
        EZ: "#b2ff66", NF: "#b2ff66", HT: "#b2ff66",
        HR: "#ff6666", SD: "#ff6666", PF: "#ff6666", DT: "#ff6666", NC: "#ff6666", HD: "#ff6666", FL: "#ff6666", FI: "#ff6666",
        RX: "#66ccff", AP: "#66ccff", SO: "#66ccff", AU: "#66ccff",
        MR: "#8c66ff", RD: "#8c66ff", CP: "#8c66ff",
        TD: "#ff66ab", TP: "#ff66ab", V2: "#ffff66"
    };

    function readJson(id) {
        var el = document.getElementById(id);
        if (!el) return null;
        try { return JSON.parse(el.textContent); } catch (e) { return null; }
    }
    function t(key, vars) {
        var s = T[key] != null ? String(T[key]) : key;
        if (vars) s = s.replace(/\{(\w+)\}/g, function (m, k) { return vars[k] != null ? vars[k] : m; });
        return s;
    }
    function esc(s) {
        return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
            return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
        });
    }
    function num(n) { return new Intl.NumberFormat(LOCALE).format(Math.round(Number(n) || 0)); }
    function dec(n, d) { return new Intl.NumberFormat(LOCALE, { minimumFractionDigits: d, maximumFractionDigits: d }).format(Number(n) || 0); }
    function plural(n, forms) {
        var f = String(forms).split("|");
        n = Math.abs(Math.round(n));
        if (LANG === "pl") {
            if (n === 1) return f[0];
            var a = n % 10, b = n % 100;
            if (a >= 2 && a <= 4 && (b < 12 || b > 14)) return f[1] || f[0];
            return f[2] || f[1] || f[0];
        }
        return n === 1 ? f[0] : (f[1] || f[0]);
    }
    function fmtDate(iso, withYear) {
        if (!iso) return "";
        var p = iso.split("-");
        var d = new Date(Date.UTC(+p[0], +p[1] - 1, +p[2], 12));
        var o = { day: "numeric", month: "long", timeZone: "UTC" };
        if (withYear) o.year = "numeric";
        return new Intl.DateTimeFormat(LOCALE, o).format(d);
    }
    function fmtTime(ms) {
        var min = Math.round((Number(ms) || 0) / 60000);
        if (min < 60) return min + " min";
        var h = Math.floor(min / 60), m = min % 60;
        return num(h) + " h" + (m ? " " + m + " min" : "");
    }
    function cover(setId, kind) {
        if (setId >= 1073741824) return "https://c.taksiegra.ovh/api/v1/bss/bg/" + setId;
        return "https://assets.ppy.sh/beatmaps/" + setId + "/covers/" + (kind || "cover") + ".jpg";
    }
    function bg(url) { return "background-image:url('" + String(url).replace(/['"()\\]/g, "") + "')"; }
    function hue(s) {
        var h = 0;
        for (var i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) % 360;
        return h;
    }
    function initials(name, size) {
        var n = String(name || "?");
        return '<span class="ini" style="background:hsl(' + hue(n) + ',62%,46%)' + (size ? ";width:" + size + "px;height:" + size + "px" : "") + '">' + esc(n.charAt(0).toUpperCase()) + "</span>";
    }
    function hex(acr, size) {
        size = size || 46;
        var w = size, h = Math.round(size * 0.72), c = MOD_COLORS[acr] || "#ff9ec8";
        var cut = Math.round(h * 0.32);
        var pts = [cut + ",0", (w - cut) + ",0", w + "," + (h / 2), (w - cut) + "," + h, cut + "," + h, "0," + (h / 2)].join(" ");
        return '<span class="wr-hex" title="' + esc(acr) + '"><svg width="' + w + '" height="' + h + '" viewBox="0 0 ' + w + " " + h + '"><polygon points="' + pts + '" fill="' + c + '"/></svg><b style="font-size:' + Math.round(size * 0.34) + 'px">' + esc(acr) + "</b></span>";
    }
    function avatarUrl(id) { return AVATAR + "/" + id + (AVATAR_V ? "?v=" + encodeURIComponent(AVATAR_V) : ""); }
    function modeUrl(mode, summary) {
        var base = location.pathname;
        return base + "?mode=" + mode + (summary ? "#summary" : "");
    }

    /* ---------- plain screens ---------- */
    if (STATE === "login" || STATE === "empty" || !D) {
        var html = '<div class="wr-plain"><img src="/img/tsg.png" alt="TSG">';
        if (STATE === "login" || !D) {
            html += "<h1>" + esc(t("login_title")) + "</h1><p>" + esc(t("login_text")) + "</p>" +
                '<a class="wr-btn" href="/login?path=' + encodeURIComponent(location.pathname) + '">' + esc(t("login_btn")) + "</a>";
        } else {
            html += "<h1>" + esc(t("empty_title")) + "</h1><p>" + esc(t("empty_text", { name: D.user.name, year: YEAR })) + "</p>" +
                '<a class="wr-btn" href="/u/' + D.user.id + '">' + esc(t("profile")) + "</a>";
        }
        app.innerHTML = html + "</div>";
        return;
    }

    var S = D.stats || {};
    var MODE = D.mode;
    var MODE_NAME = MODE_NAMES[MODE] || "osu!";
    var U = D.user;
    var passes = S.passes || 0;
    var plays = S.plays || 0;
    var most = (S.mostPlayed || [])[0];
    var top = S.topPlays || [];
    var mappers = S.mappers || [];
    var mods = S.mods || [];
    var now = new Date();
    var monthsDone = YEAR < now.getFullYear() ? 12 : now.getMonth() + 1;

    /* ---------- decorative shapes ---------- */
    function shapes(kind, c1, c2) {
        if (kind === "rings") {
            return '<div class="wr-shapes"><svg class="wr-spin" style="right:-120px;top:-90px;width:360px;height:360px" viewBox="0 0 200 200"><circle cx="100" cy="100" r="90" fill="none" stroke="' + c1 + '" stroke-width="14" stroke-dasharray="40 18"/><circle cx="100" cy="100" r="58" fill="none" stroke="' + c2 + '" stroke-width="10"/></svg>' +
                '<svg class="wr-float" style="left:-70px;bottom:-60px;width:220px;height:220px" viewBox="0 0 100 100"><circle cx="50" cy="50" r="46" fill="' + c2 + '"/></svg></div>';
        }
        if (kind === "blob") {
            return '<div class="wr-shapes"><svg class="wr-float" style="left:-90px;top:-80px;width:340px;height:340px" viewBox="0 0 200 200"><path fill="' + c1 + '" d="M44.7,-58.5C56.6,-47.4,64.2,-32.2,68.2,-15.6C72.2,1,72.6,19,65,33.1C57.4,47.2,41.8,57.4,24.6,64.6C7.4,71.8,-11.4,76,-28.4,70.6C-45.4,65.2,-60.6,50.2,-68.4,32.4C-76.2,14.6,-76.6,-6,-69.6,-23.1C-62.6,-40.2,-48.2,-53.8,-32.5,-63.8C-16.8,-73.8,0.2,-80.2,15.3,-76.4C30.4,-72.6,32.8,-69.6,44.7,-58.5Z" transform="translate(100 100)"/></svg>' +
                '<svg class="wr-spin" style="right:-60px;bottom:-60px;width:240px;height:240px" viewBox="0 0 100 100"><rect x="18" y="18" width="64" height="64" rx="10" fill="none" stroke="' + c2 + '" stroke-width="8"/></svg></div>';
        }
        if (kind === "stripes") {
            var s = "";
            for (var i = 0; i < 7; i++) s += '<rect x="' + (i * 34 - 40) + '" y="-20" width="16" height="320" fill="' + (i % 2 ? c1 : c2) + '" transform="rotate(24 100 140)"/>';
            return '<div class="wr-shapes"><svg class="wr-float" style="right:-60px;top:-40px;width:260px;height:300px;opacity:.9" viewBox="0 0 200 280">' + s + "</svg></div>";
        }
        if (kind === "dots") {
            var d = "";
            for (var y = 0; y < 6; y++) for (var x = 0; x < 6; x++) d += '<circle cx="' + (x * 30 + 15) + '" cy="' + (y * 30 + 15) + '" r="6" fill="' + ((x + y) % 3 ? c1 : c2) + '"/>';
            return '<div class="wr-shapes"><svg class="wr-float" style="right:-30px;top:60px;width:200px;height:200px" viewBox="0 0 180 180">' + d + "</svg></div>";
        }
        return "";
    }
    function slide(cls, bgc, fg, inner, extra) {
        return '<section class="wr-slide ' + (cls || "") + '" style="--bg:' + bgc + ";--fg:" + fg + '">' + (extra || "") + inner + "</section>";
    }
    function a(html, delay, kind) {
        return '<div class="wr-a' + (kind ? " " + kind : "") + '" style="--d:' + (delay || 0) + 's">' + html + "</div>";
    }
    function count(n, fmt) { return '<span data-count="' + (Number(n) || 0) + '" data-fmt="' + (fmt || "int") + '">0</span>'; }

    /* ---------- slides ---------- */
    var slides = [];
    var bestMonth = 0;
    (S.months || []).forEach(function (v, i) { if (v > (S.months[bestMonth] || 0)) bestMonth = i; });
    var bestHour = 0;
    (S.hours || []).forEach(function (v, i) { if (v > (S.hours[bestHour] || 0)) bestHour = i; });

    // 0 intro
    (function () {
        var chips = D.modes.map(function (m) {
            return '<button type="button" class="wr-mode' + (m.mode === MODE ? " on" : "") + '" data-mode="' + m.mode + '">' + esc(MODE_NAMES[m.mode]) + "<small>" + num(m.plays) + "</small></button>";
        }).join("");
        slides.push({
            noAuto: true,
            html: slide("wr-intro", "#2b0f4a", "#ff9ed2",
                a('<div class="wr-logo">TSG Wrapped ' + YEAR + "</div>", 0) +
                a('<img class="wr-avatar" src="' + esc(avatarUrl(U.id)) + '" alt="" onerror="this.src=\'/img/tsg.png\'" style="margin:22px auto 0">', .15, "pop") +
                a("<h1>" + esc(t("intro_hi", { name: U.name })) + "</h1>", .3) +
                a('<p class="wr-text" style="margin-top:4px">' + esc(t("intro_lead", { year: YEAR })) + "</p>", .45) +
                (D.modes.length > 1 ? a('<div class="wr-modes">' + chips + "</div>", .6) : a('<div class="wr-modes"><span class="wr-pill">' + esc(MODE_NAME) + "</span></div>", .6)) +
                a('<button type="button" class="wr-btn" data-act="start">' + esc(t("start")) + "</button>", .75) +
                a('<div class="wr-hint">' + esc(t("tap_hint")) + "</div>", .9),
                shapes("rings", "#ff66aa", "#3d1a66"))
        });
    })();

    // 1 plays
    slides.push({
        html: slide("", "#ff4fa3", "#1a0b2e",
            a('<p class="wr-kicker">' + esc(t("plays_kicker", { year: YEAR })) + "</p>", 0) +
            a('<p class="wr-big">' + count(plays) + "</p>", .2, "pop") +
            a('<p class="wr-unit">' + esc(plural(plays, t("plays_unit"))) + "</p>", .35) +
            a('<p class="wr-text"><b>' + esc(t("plays_time", { time: fmtTime(S.timeMs) })) + "</b>, " + esc(t("plays_maps", { n: num(S.maps) })) + ".</p>", .9) +
            a('<p class="wr-small">' + esc(t("plays_passes", { n: num(passes) })) + "</p>", 1.2),
            shapes("blob", "#ff7ec0", "#1a0b2e"))
    });

    // 2 dedication
    if (S.players > 0) {
        var dedText = S.playRank === 1
            ? t("ded_first", { mode: MODE_NAME, y: num(S.players) })
            : (S.players <= 40
                ? t("ded_rank", { r: S.playRank, y: num(S.players) }) + " " + t("ded_text", { x: num(S.players - S.playRank), y: num(S.players), mode: MODE_NAME })
                : t("ded_text", { x: num(S.players - S.playRank), y: num(S.players), mode: MODE_NAME }));
        slides.push({
            html: slide("", "#2338c4", "#d7ff3a",
                a('<p class="wr-kicker">' + esc(t("ded_kicker")) + "</p>", 0) +
                a('<p class="wr-big" style="font-size:clamp(60px,19vw,96px)">' + esc(t("ded_top", { p: fmtPct(S.topPercent) })) + "</p>", .2, "pop") +
                a('<p class="wr-text" style="color:#fff">' + esc(dedText) + "</p>", .6) +
                a('<p class="wr-small" style="color:#fff">' + esc(t("ded_server", { n: num(S.serverPlays) })) + "</p>", .9),
                shapes("stripes", "#d7ff3a", "#4a5dff"))
        });
    }
    function fmtPct(p) {
        p = Number(p) || 0;
        if (p >= 10) return num(Math.round(p));
        if (p >= 1) return dec(p, p % 1 ? 1 : 0);
        return dec(p, 2);
    }

    // 3 month + hour
    if (plays > 0) {
        var mx = Math.max.apply(null, S.months || [1]) || 1;
        var ms = (T.months_short || "").split("|");
        var bars = (S.months || []).map(function (v, i) {
            return '<div class="' + (i === bestMonth ? "max" : "") + '"><b data-h="' + Math.max(v ? 4 : 0, Math.round(v / mx * 100)) + '" style="' + (i >= monthsDone ? "visibility:hidden" : "") + '"></b><span>' + esc(ms[i] || i + 1) + "</span></div>";
        }).join("");
        var hx = Math.max.apply(null, S.hours || [1]) || 1;
        var hbars = (S.hours || []).map(function (v, i) {
            return '<b class="' + (i === bestHour ? "max" : "") + '" data-h="' + Math.max(v ? 6 : 0, Math.round(v / hx * 100)) + '"></b>';
        }).join("");
        var type = bestHour < 5 ? "type_night" : bestHour < 11 ? "type_morning" : bestHour < 18 ? "type_day" : "type_evening";
        var mNames = (T.months || "").split("|");
        slides.push({
            html: slide("", "#c6f432", "#10240a",
                a('<p class="wr-kicker">' + esc(t("month_kicker")) + "</p>", 0) +
                a('<p class="wr-mid" style="text-transform:capitalize">' + esc(mNames[bestMonth] || "") + "</p>", .15, "left") +
                a('<p class="wr-small" style="opacity:1">' + esc(t("month_text", { n: num(S.months[bestMonth]) })) + "</p>", .3) +
                a('<div class="wr-months">' + bars + "</div>", .35) +
                a('<p class="wr-text" style="margin-top:26px"><span class="wr-pill">' + esc(t(type)) + "</span></p>", .8, "pop") +
                a('<p class="wr-small" style="opacity:1">' + esc(t("hour_text", { h: (bestHour < 10 ? "0" : "") + bestHour })) + "</p>", .95) +
                a('<div class="wr-hours">' + hbars + '</div><div class="wr-hours-axis"><span>0</span><span>6</span><span>12</span><span>18</span><span>23</span></div>', 1),
                "")
        });
    }

    // 4 streak
    if (S.streak > 0) {
        slides.push({
            html: slide("", "#ff7a1a", "#2b0a00",
                a('<p class="wr-kicker">' + esc(t("streak_kicker")) + "</p>", 0) +
                a('<p class="wr-big">' + count(S.streak) + "</p>", .2, "pop") +
                a('<p class="wr-unit">' + esc(plural(S.streak, t("streak_unit"))) + "</p>", .35) +
                a('<p class="wr-text">' + esc(t("streak_text", { from: fmtDate(S.streakFrom), to: fmtDate(S.streakTo) })) + "</p>", .6) +
                a('<p class="wr-small" style="opacity:1">' + esc(t("active_days", { n: num(S.activeDays) })) + "</p>", .9) +
                (S.busiestDay ? a('<p class="wr-small" style="opacity:1"><b>' + esc(t("busiest", { date: fmtDate(S.busiestDay), n: num(S.busiestPlays) })) + "</b></p>", 1.1) : ""),
                shapes("dots", "#ffb36b", "#2b0a00"))
        });
    }

    // 5 first play
    if (S.firstPlay) {
        var f = S.firstPlay;
        slides.push({
            html: slide("", "#120a1f", "#fff",
                a('<p class="wr-kicker">' + esc(t("first_kicker")) + "</p>", 0) +
                a(mapCard(f), .25, "pop") +
                a('<p class="wr-text">' + esc(t("first_text", { year: YEAR, date: fmtDate(f.date) })) + "</p>", .7),
                '<div class="wr-cover" style="' + bg(cover(f.setId)) + ';filter:blur(14px) saturate(1.2)"></div>')
        });
    }
    function mapCard(m) {
        return '<div class="wr-mapcard"><div class="img" style="' + bg(cover(m.setId)) + '"></div><div class="meta"><div class="t">' + esc(m.title) + '</div><div class="a">' + esc(m.artist) + '</div><div class="v">[' + esc(m.version) + "] " + esc(m.creator) + "</div></div></div>";
    }

    // 6 most played map
    if (most) {
        var rest = (S.mostPlayed || []).slice(1, 5).map(function (m, i) {
            return '<div class="wr-minirow"><span class="n">' + (i + 2) + '</span><span class="img" style="' + bg(cover(m.setId, "list")) + '"></span><span class="tx">' + esc(m.title) + " [" + esc(m.version) + ']</span><span class="c">' + num(m.plays) + "</span></div>";
        }).join("");
        slides.push({
            html: slide("", "#120a1f", "#fff",
                a('<p class="wr-kicker">' + esc(t("most_kicker")) + "</p>", 0) +
                a(mapCard(most), .2, "pop") +
                a('<p class="wr-mid" style="margin-top:18px;color:#ff9ed2">' + count(most.plays) + " " + esc(plural(most.plays, t("most_unit"))) + "</p>", .6) +
                (rest ? a('<p class="wr-small" style="margin-top:20px;font-weight:600;opacity:1">' + esc(t("most_rest")) + '</p><div class="wr-stack" style="margin-top:8px">' + rest + "</div>", 1) : ""),
                '<div class="wr-cover" style="' + bg(cover(most.setId)) + '"></div>')
        });
    }

    // 7 mappers
    if (mappers.length) {
        var list = mappers.slice(0, 5).map(function (m, i) {
            return a('<li><span class="n">' + (i + 1) + "</span>" + initials(m.name) + '<span class="nm">' + esc(m.name) + '</span><span class="ct">' + num(m.plays) + "<br>" + esc(plural(m.plays, t("s_plays_unit"))) + "</span></li>", .25 + i * .15, "left");
        }).join("");
        slides.push({
            html: slide("", "#8f4dff", "#fff",
                a('<p class="wr-kicker">' + esc(t("mappers_kicker")) + "</p>", 0) +
                a('<p class="wr-small">' + esc(t("mappers_lead")) + "</p>", .1) +
                '<ul class="wr-rank">' + list + "</ul>",
                shapes("rings", "#b48aff", "#6a2fe0"))
        });
    }

    // 8 mods
    (function () {
        var inner = a('<p class="wr-kicker">' + esc(t("mods_kicker")) + "</p>", 0);
        if (!mods.length) {
            inner += a('<p class="wr-mid">NM</p>', .2, "pop") + a('<p class="wr-text">' + esc(t("mods_pure")) + "</p>", .5);
        } else {
            var topMod = mods[0];
            inner += a('<div class="wr-hexes">' + mods.slice(0, 5).map(function (m) { return hex(m.acr, 64); }).join("") + "</div>", .2, "pop");
            inner += '<div class="wr-modbars">' + mods.slice(0, 5).map(function (m, i) {
                var pc = plays ? Math.round(m.plays / plays * 100) : 0;
                return a('<div class="wr-modbar"><span style="width:44px;font-weight:800">' + esc(m.acr) + '</span><span class="track"><span class="fill" data-w="' + pc + '" style="background:' + (MOD_COLORS[m.acr] || "#ff9ec8") + '"></span></span><span class="pc">' + pc + "%</span></div>", .35 + i * .1);
            }).join("") + "</div>";
            inner += a('<p class="wr-text">' + esc(t("mods_text", { mod: topMod.acr, p: plays ? Math.round(topMod.plays / plays * 100) : 0 })) + "</p>", .9);
            if (S.noModPlays > 0) inner += a('<p class="wr-small">' + esc(t("mods_none", { p: Math.round(S.noModPlays / plays * 100) })) + "</p>", 1.05);
        }
        slides.push({ html: slide("", "#151018", "#fff", inner, shapes("blob", "#2a1f33", "#ff66aa")) });
    })();

    // 9 accuracy + grades
    if (passes > 0) {
        var G = S.grades || {};
        var order = ["XH", "X", "SH", "S", "A", "B", "C", "D"];
        var gs = order.filter(function (g) { return G[g]; }).slice(0, 8).map(function (g, i) {
            return a('<div class="cell"><img src="/img/ranking/ranking-' + g + '.png" alt="' + g + '"><b>' + num(G[g]) + "</b></div>", .6 + i * .07, "pop");
        }).join("");
        slides.push({
            html: slide("", "#fbe7a6", "#2a0f45",
                a('<p class="wr-kicker">' + esc(t("acc_kicker")) + "</p>", 0) +
                a('<p class="wr-big">' + count(S.avgAcc, "pct") + "</p>", .2, "pop") +
                a('<p class="wr-text">' + esc(t("acc_text", { n: num(passes) })) + "</p>", .4) +
                (gs ? a('<p class="wr-small" style="margin-top:22px;font-weight:600;opacity:1">' + esc(t("grades_title")) + "</p>", .5) + '<div class="wr-grades">' + gs + "</div>" : ""),
                shapes("dots", "#f3cf6a", "#ff66aa"))
        });

        // 10 records
        slides.push({
            html: slide("", "#0b3d2e", "#5bffb0",
                a('<p class="wr-kicker">' + esc(t("records_kicker")) + "</p>", 0) +
                '<div class="wr-records">' +
                a('<div class="row"><div class="lb">' + esc(t("s_pp")) + '</div><div class="vl">' + count(S.maxPp) + "pp</div></div>", .2, "left") +
                a('<div class="row"><div class="lb">' + esc(t("s_score")) + '</div><div class="vl">' + count(S.maxScore) + "</div></div>", .4, "left") +
                a('<div class="row"><div class="lb">' + esc(t("s_combo")) + '</div><div class="vl">' + count(S.maxCombo) + "x</div></div>", .6, "left") +
                "</div>",
                shapes("stripes", "#0f5a43", "#5bffb0"))
        });
    }

    // 11 top plays
    if (top.length) {
        var rows = top.slice(0, 5).map(function (p, i) {
            return a('<li><span class="img" style="' + bg(cover(p.setId, "card")) + '"><img src="/img/ranking/ranking-' + esc(p.grade) + '.png" alt="" onerror="this.remove()"></span><div class="tx"><div class="tt">' + esc(p.title) + '</div><div class="vv">[' + esc(p.version) + "]" + (p.mods ? " +" + esc(p.mods) : "") + " " + dec(p.acc, 2) + '%</div></div><span class="pp">' + num(p.pp) + "<small>pp</small></span></li>", .2 + i * .14, "left");
        }).join("");
        slides.push({
            html: slide("", "#1d0f33", "#fff",
                a('<p class="wr-kicker" style="color:#ff9ed2">' + esc(t("top_kicker", { year: YEAR })) + "</p>", 0) +
                '<ul class="wr-top-list">' + rows + "</ul>",
                shapes("rings", "#3a1d63", "#2a1548"))
        });
    }

    // 12 extras
    (function () {
        var cells = [];
        if (S.rankNow) cells.push(["#" + num(S.rankNow), t("rank_now")]);
        if (S.ppNow) cells.push([num(S.ppNow), t("pp_now")]);
        if (S.medals != null) cells.push([num(S.medals), t("s_medals")]);
        if (S.replayViews) cells.push([num(S.replayViews), t("s_replays")]);
        cells.push([fmtTime(S.timeMs), t("s_time")]);
        if (S.activeDays) cells.push([num(S.activeDays), t("active_label")]);
        if (cells.length < 2) return;
        slides.push({
            html: slide("", "#ff4f5e", "#fff3c4",
                a('<p class="wr-kicker">' + esc(t("extra_kicker")) + "</p>", 0) +
                '<div class="wr-extra">' + cells.slice(0, 6).map(function (c, i) {
                    return a('<div class="cell"><div class="vl">' + esc(c[0]) + '</div><div class="lb">' + esc(c[1]) + "</div></div>", .15 + i * .1, "pop");
                }).join("") + "</div>",
                shapes("blob", "#ff7a85", "#c2263a"))
        });
    })();

    // 13 outro
    slides.push({
        noAuto: true,
        html: slide("wr-intro", "#120a1f", "#ff9ed2",
            a('<img src="/img/tsg.png" alt="TSG" style="width:96px;height:96px;border-radius:50%;background:#fff;padding:6px;object-fit:contain;margin:0 auto">', 0, "pop") +
            a("<h1>" + esc(t("outro_kicker", { year: YEAR })) + "</h1>", .2) +
            a('<p class="wr-text" style="color:#fff">' + esc(t("outro_text", { next: YEAR + 1 })) + "</p>", .4) +
            a('<button type="button" class="wr-btn" data-act="summary">' + esc(t("see_summary")) + "</button>", .6) +
            a('<button type="button" class="wr-btn ghost" data-act="replay" style="margin-top:12px">' + esc(t("replay")) + "</button>", .7),
            shapes("rings", "#ff66aa", "#2b1446"))
    });

    /* ---------- summary card ---------- */
    function summaryHtml() {
        function stat(label, value, raw) {
            return '<div class="wr-stat"><span class="lb">' + esc(label) + '</span><div class="vl">' + (raw ? value : esc(value)) + "</div></div>";
        }
        var stats = [
            stat(t("s_dedication"), t("ded_top", { p: fmtPct(S.topPercent) })),
            stat(t("s_playcount"), num(plays)),
            stat(t("s_acc"), passes ? dec(S.avgAcc, 2) + "%" : t("no_data")),
            stat(t("s_score"), num(S.maxScore)),
            stat(t("s_combo"), num(S.maxCombo)),
            stat(t("s_pp"), num(S.maxPp)),
            stat(t("s_medals"), num(S.medals))
        ];
        if (S.replayViews) stats.push(stat(t("s_replays"), num(S.replayViews)));
        stats.push(stat(t("s_streak"), num(S.streak) + " " + plural(S.streak, t("streak_unit"))));
        stats.push(stat(t("s_time"), fmtTime(S.timeMs)));
        if (mods.length) stats.push('<div class="wr-stat wide"><span class="lb">' + esc(t("s_mods")) + '</span><div class="wr-hexes">' + mods.slice(0, 5).map(function (m) { return hex(m.acr, 40); }).join("") + "</div></div>");

        var mp = mappers.map(function (m) {
            return '<div class="wr-mapper">' + initials(m.name) + '<div><div class="nm">' + esc(m.name) + '</div><div class="pl">' + num(m.plays) + " " + esc(plural(m.plays, t("s_plays_unit"))) + "</div></div></div>";
        }).join("");
        var tp = top.map(function (p) {
            return '<a class="wr-play" href="/scores/' + encodeURIComponent(p.scoreId) + '"><span class="img" style="' + bg(cover(p.setId, "card")) + '"></span><div><div class="tt" title="' + esc(p.title + " [" + p.version + "]") + '">' + esc(p.title) + '</div><div class="pp"><i></i>' + num(p.pp) + "pp</div></div></a>";
        }).join("");

        var tint = { 0: "rgba(255,102,170,.18)", 1: "rgba(255,120,60,.18)", 2: "rgba(90,200,120,.18)", 3: "rgba(120,140,255,.2)" }[MODE % 4] || "rgba(255,102,170,.18)";
        var html = '<div class="wr-card" style="--tint:' + tint + '"><div class="wr-card-bg">' +
            (most ? '<div class="cov" style="' + bg(cover(most.setId)) + '"></div>' : "") +
            '<div class="tint"></div>' + (most ? '<div class="ghost">' + esc(most.title) + "</div>" : "") + "</div>" +
            '<div class="wr-card-head"><div class="wr-id"><img class="logo" src="/img/tsg.png" alt="TSG"><img class="av" src="' + esc(avatarUrl(U.id)) + '" alt="" onerror="this.style.visibility=\'hidden\'">' +
            '<img class="flag" src="/img/flags/' + esc(U.country) + '.svg" alt="' + esc(U.country.toUpperCase()) + '" onerror="this.remove()"><span class="nm">' + esc(U.name) + "</span></div>" +
            '<div class="wr-brand">' + brandMark() + '<span class="w">tsg!wrapped<span>' + YEAR + "</span></span></div></div>" +
            '<div class="wr-stats">' + stats.join("") + "</div><hr>" +
            (mp ? '<div class="wr-sec">' + esc(t("s_mappers")) + '</div><div class="wr-mappers">' + mp + "</div>" : "") +
            (tp ? '<div class="wr-sec">' + esc(t("s_top")) + '</div><div class="wr-plays">' + tp + "</div>" : "") +
            "</div>" +
            '<div class="wr-actions"><button type="button" class="wr-btn" data-act="replay">' + esc(t("replay")) + "</button>" +
            (D.modes.length > 1 ? '<button type="button" class="wr-btn ghost" data-act="modes">' + esc(t("other_mode")) + " (" + esc(MODE_NAME) + ")</button>" : "") +
            '<a class="wr-btn ghost" href="/u/' + U.id + "?mode=" + MODE + '">' + esc(t("profile")) + "</a></div>" +
            modeSheet(true);
        return html;
    }
    function brandMark() {
        return '<svg viewBox="0 0 60 60" aria-hidden="true"><circle cx="30" cy="30" r="24" fill="none" stroke="#fbe7a6" stroke-width="5" stroke-dasharray="118 33" stroke-linecap="round" transform="rotate(-60 30 30)"/>' +
            '<circle cx="30" cy="30" r="14" fill="#ff66aa"/><path d="M24 27h12M30 27v10" stroke="#160c1d" stroke-width="3.4" stroke-linecap="round"/></svg>';
    }
    function modeSheet(summary) {
        return '<div class="wr-sheet" data-sheet><div class="wr-sheet-in"><h3>' + esc(t("intro_pick")) + '</h3><div class="wr-modes">' +
            D.modes.map(function (m) {
                return '<a class="wr-mode' + (m.mode === MODE ? " on" : "") + '" style="text-decoration:none" href="' + esc(modeUrl(m.mode, summary)) + '">' + esc(MODE_NAMES[m.mode]) + "<small>" + num(m.plays) + "</small></a>";
            }).join("") + "</div></div></div>";
    }

    /* ---------- build ---------- */
    app.innerHTML =
        '<div class="wr-stage" id="wr-stage">' +
        '<div class="wr-top"><div class="wr-progress">' + slides.map(function () { return "<span><i></i></span>"; }).join("") + "</div>" +
        '<div class="wr-bar"><img src="/img/tsg.png" alt="TSG"><span>TSG Wrapped ' + YEAR + '</span><span class="wr-bar-mode">' + esc(MODE_NAME) + '</span><span class="wr-bar-sp"></span>' +
        '<button type="button" class="wr-iconbtn" data-act="pause" aria-label="' + esc(t("pause")) + '"><svg viewBox="0 0 16 16"><rect x="3" y="2" width="3.5" height="12" rx="1"/><rect x="9.5" y="2" width="3.5" height="12" rx="1"/></svg></button>' +
        '<button type="button" class="wr-iconbtn" data-act="summary" aria-label="' + esc(t("see_summary")) + '"><svg viewBox="0 0 16 16"><path d="M3.3 2.2 8 6.9l4.7-4.7 1.1 1.1L9.1 8l4.7 4.7-1.1 1.1L8 9.1l-4.7 4.7-1.1-1.1L6.9 8 2.2 3.3z"/></svg></button></div></div>' +
        '<div class="wr-tap prev" data-tap="prev"></div><div class="wr-tap next" data-tap="next"></div>' +
        slides.map(function (s) { return s.html; }).join("") +
        "</div>" +
        '<div class="wr-summary" id="wr-summary"></div>';

    var stage = document.getElementById("wr-stage");
    var summary = document.getElementById("wr-summary");
    var els = stage.querySelectorAll(".wr-slide");
    var segs = stage.querySelectorAll(".wr-progress span");
    var cur = -1, paused = false, startedAt = 0, elapsed = 0, raf = 0;

    function go(i) {
        if (i < 0) i = 0;
        if (i >= els.length) { openSummary(); return; }
        if (cur >= 0) els[cur].classList.remove("is-active");
        cur = i;
        var el = els[cur];
        // restart css animations
        void el.offsetWidth;
        el.classList.add("is-active");
        stage.classList.toggle("no-tap", !!slides[cur].noAuto);
        segs.forEach(function (s, k) {
            s.classList.toggle("done", k < cur);
            s.querySelector("i").style.width = k < cur ? "100%" : "0";
        });
        elapsed = 0;
        startedAt = performance.now();
        animateNumbers(el);
        setTimeout(function () { grow(el); }, 250);
    }
    function grow(el) {
        el.querySelectorAll("[data-h]").forEach(function (b) { b.style.height = b.dataset.h + "%"; });
        el.querySelectorAll("[data-w]").forEach(function (b) { b.style.width = b.dataset.w + "%"; });
    }
    function animateNumbers(el) {
        el.querySelectorAll("[data-count]").forEach(function (n) {
            var target = parseFloat(n.dataset.count), fmt = n.dataset.fmt, t0 = performance.now() + 250, dur = 1400;
            function f(now) {
                var p = Math.min(1, Math.max(0, (now - t0) / dur));
                var e = 1 - Math.pow(1 - p, 3);
                var v = target * e;
                n.textContent = fmt === "pct" ? dec(v, 2) + "%" : num(v);
                if (p < 1 && el.classList.contains("is-active")) requestAnimationFrame(f);
                else n.textContent = fmt === "pct" ? dec(target, 2) + "%" : num(target);
            }
            requestAnimationFrame(f);
        });
    }
    function tick(now) {
        raf = requestAnimationFrame(tick);
        if (cur < 0 || document.body.classList.contains("wr-summary-open")) return;
        var s = slides[cur];
        var bar = segs[cur] && segs[cur].querySelector("i");
        if (s.noAuto) { if (bar) bar.style.width = cur === els.length - 1 ? "100%" : "0"; return; }
        if (paused) { startedAt = now - elapsed; return; }
        elapsed = now - startedAt;
        var p = Math.min(1, elapsed / SLIDE_MS);
        if (bar) bar.style.width = (p * 100) + "%";
        if (p >= 1) go(cur + 1);
    }
    function openSummary() {
        summary.innerHTML = summaryHtml();
        document.body.classList.add("wr-summary-open");
        window.scrollTo(0, 0);
        if (location.hash !== "#summary") history.replaceState(null, "", location.pathname + location.search + "#summary");
    }
    function closeSummary() {
        document.body.classList.remove("wr-summary-open");
        history.replaceState(null, "", location.pathname + location.search);
        go(0);
    }
    function setPaused(v) {
        paused = v;
        var b = stage.querySelector('[data-act="pause"] svg');
        if (b) b.innerHTML = v ? '<path d="M4 2.5v11l9-5.5z"/>' : '<rect x="3" y="2" width="3.5" height="12" rx="1"/><rect x="9.5" y="2" width="3.5" height="12" rx="1"/>';
    }

    // taps: short tap = navigate, hold = pause
    var holdTimer = 0, held = false;
    stage.addEventListener("pointerdown", function (e) {
        if (!e.target.closest("[data-tap]")) return;
        held = false;
        holdTimer = setTimeout(function () { held = true; setPaused(true); }, 220);
    });
    stage.addEventListener("pointerup", function (e) {
        clearTimeout(holdTimer);
        var tap = e.target.closest("[data-tap]");
        if (!tap) return;
        if (held) { held = false; setPaused(false); return; }
        go(tap.dataset.tap === "prev" ? cur - 1 : cur + 1);
    });
    stage.addEventListener("pointercancel", function () { clearTimeout(holdTimer); if (held) { held = false; setPaused(false); } });

    document.addEventListener("click", function (e) {
        var btn = e.target.closest("[data-act]");
        var chip = e.target.closest("button.wr-mode[data-mode]");
        if (chip) { location.href = modeUrl(chip.dataset.mode, false); return; }
        var sheet = e.target.closest("[data-sheet]");
        if (sheet && e.target === sheet) { sheet.classList.remove("open"); return; }
        if (!btn) return;
        var act = btn.dataset.act;
        if (act === "start") go(1);
        else if (act === "summary") openSummary();
        else if (act === "replay") closeSummary();
        else if (act === "pause") setPaused(!paused);
        else if (act === "modes") { var sh = summary.querySelector("[data-sheet]"); if (sh) sh.classList.add("open"); }
    });
    document.addEventListener("keydown", function (e) {
        if (document.body.classList.contains("wr-summary-open")) {
            if (e.key === "Escape") { var sh = summary.querySelector("[data-sheet].open"); if (sh) sh.classList.remove("open"); }
            return;
        }
        if (e.key === "ArrowRight" || e.key === " ") { e.preventDefault(); go(cur + 1); }
        else if (e.key === "ArrowLeft") go(cur - 1);
        else if (e.key === "Escape") openSummary();
        else if (e.key === "p" || e.key === "P") setPaused(!paused);
    });
    document.addEventListener("visibilitychange", function () { if (document.hidden) setPaused(true); });

    if (location.hash === "#summary") { go(0); openSummary(); }
    else go(0);
    raf = requestAnimationFrame(tick);
})();
