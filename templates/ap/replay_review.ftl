<#-- who sent a replay and what accepting it would give, above the analysis -->
<#assign modeNames = {"0":"osu!","1":"osu!taiko","2":"osu!catch","3":"osu!mania","4":"Relax osu!","5":"Relax taiko","6":"Relax catch","8":"Autopilot","12":"Cheat osu!","13":"Cheat taiko","14":"Cheat catch","15":"Cheat mania","16":"Cheat + Relax osu!","17":"Cheat + Relax taiko","18":"Cheat + Relax catch"}>
<div class="card rounded mb-4" id="replayReview" data-id="${review.id?c}">
  <div class="card-header bg-body d-flex justify-content-between align-items-center py-3 flex-wrap gap-2">
    <span class="fw-bold"><i class="fa-solid fa-film me-2"></i>${t["review.title"]} #${review.id?c}</span>
    <div class="d-flex gap-2">
      <a href="/ap/replays/download?id=${review.id?c}" class="btn btn-sm btn-outline-secondary" data-turbo="false"><i class="fa-solid fa-download me-1"></i>${t["review.download"]}</a>
      <#if review.status == 0>
      <form data-turbo="false" method="post" action="/ap/replays/action" onsubmit="return confirm('${t["review.confirm"]?replace("{player}", review.uploader)?js_string}')">
        <input type="hidden" name="id" value="${review.id?c}"><input type="hidden" name="action" value="approve">
        <button type="submit" class="btn btn-sm btn-success"><i class="fa-solid fa-check me-1"></i>${t["review.accept"]}</button>
      </form>
      <form data-turbo="false" method="post" action="/ap/replays/action" onsubmit="var why = prompt('${t["review.reason"]?js_string}', ''); if (why === null) return false; this.reason.value = why; return true;">
        <input type="hidden" name="id" value="${review.id?c}"><input type="hidden" name="action" value="reject"><input type="hidden" name="reason" value="">
        <button type="submit" class="btn btn-sm btn-danger"><i class="fa-solid fa-xmark me-1"></i>${t["review.reject"]}</button>
      </form>
      <#elseif review.status == 1>
      <span class="badge text-bg-success align-self-center">${t["review.accepted"]}</span>
      <#if (review.scoreId > 0)><a href="/scores/${review.scoreId?c}" class="btn btn-sm btn-outline-secondary">${t["review.see_score"]}</a></#if>
      <#else><span class="badge text-bg-danger align-self-center">${t["review.rejected"]}</span></#if>
    </div>
  </div>
  <div class="card-body bg-body">
    <#if review.otherPlayer><div class="alert alert-danger py-2 mb-2"><i class="fa-solid fa-user-secret me-2"></i>${t["review.other_player"]} <b>${review.player}</b> / <b>${review.uploader}</b></div></#if>
    <#if review.beforeAccount><div class="alert alert-warning py-2 mb-2"><i class="fa-solid fa-clock-rotate-left me-2"></i>${t["review.before_account"]}</div></#if>
    <div data-warnings></div>
    <div class="row g-4">
      <div class="col-md-6">
        <table class="table table-sm mb-0">
          <tr><td class="text-muted">${t["review.sent"]}</td><td><a href="/u/${review.userId?c}">${review.uploader}</a></td></tr>
          <tr><td class="text-muted">${t["review.player"]}</td><td class="${review.otherPlayer?then('text-danger fw-bold','')}">${review.player}</td></tr>
          <tr><td class="text-muted">${t["review.sent_at"]}</td><td>${review.sentAt}</td></tr>
          <#if review.playedAt?has_content><tr><td class="text-muted">${t["review.played_at"]}</td><td>${review.playedAt}</td></tr></#if>
          <#if review.client?has_content><tr><td class="text-muted">${t["review.client"]}</td><td>${review.client}</td></tr></#if>
          <#if review.mods?has_content><tr><td class="text-muted">${t["review.mods"]}</td><td><#list review.mods as m><span class="badge ${review.cheat?then('text-bg-danger','text-bg-secondary')} me-1">${m}</span></#list></td></tr></#if>
        </table>
      </div>
      <div class="col-md-6">
        <div class="fw-semibold mb-2">${t["review.after"]}</div>
        <div data-loading class="text-muted small"><span class="spinner-border spinner-border-sm me-2"></span>${t["review.counting"]}</div>
        <table class="table table-sm mb-0 d-none" data-result></table>
      </div>
    </div>
  </div>
</div>
<script>
(function () {
  const box = document.getElementById('replayReview');
  if (!box || box.dataset.started) return;
  box.dataset.started = '1';
  const T = {<#list ["ranking","score","pp","no_pp","place","own","own_none","best","combo","much_pp","on_server","unranked","guessed","map_updated","error"] as k>${k}: '${t["review." + k]?js_string?no_esc}'<#sep>, </#list>};
  const MODES = {<#list modeNames?keys as k>${k}: '${modeNames[k]}'<#sep>, </#list>};
  const num = n => Number(n).toLocaleString('${(lang!"pl")?js_string?no_esc}');
  const loading = box.querySelector('[data-loading]'), table = box.querySelector('[data-result]'), warnings = box.querySelector('[data-warnings]');
  const warn = (text, kind) => { const d = document.createElement('div'); d.className = 'alert py-2 mb-2 alert-' + kind; d.textContent = text; warnings.appendChild(d); };
  const row = (name, value, strong) => { const r = table.insertRow(), a = r.insertCell(), b = r.insertCell(); a.className = 'text-muted'; a.textContent = name; b.textContent = value; if (strong) b.className = 'fw-bold'; };
  fetch('/ap/replays/preview?id=' + box.dataset.id, { credentials: 'same-origin' }).then(r => r.json()).then(d => {
    if (d.status !== 'success') throw new Error(d.message || d.code || '?');
    loading.remove(); table.classList.remove('d-none');
    row(T.ranking, MODES[d.mode] || d.mode);
    row(T.score, num(d.score), true);
    row(T.pp, d.gives_pp ? num(d.pp) + 'pp' : T.no_pp + ' (' + num(d.pp) + ')', true);
    row(T.combo, num(d.max_combo) + 'x / ' + num(d.map_max_combo) + 'x, ' + num(d.acc) + '%, ' + d.nmiss + 'x miss');
    if (d.ranked) row(T.place, '#' + d.map_rank);
    row(T.own, d.own ? num(d.own.score) + ', ' + num(Number(d.own.pp).toFixed(0)) + 'pp, ' + num(Number(d.own.acc).toFixed(2)) + '%, ' + d.own.nmiss + 'x miss' : T.own_none);
    row(T.best, d.best_pp ? num(Number(d.best_pp).toFixed(0)) + 'pp' : T.own_none);
    if (d.saved_as && ${review.status} === 0) warn(T.on_server + ' #' + d.saved_as, 'danger');
    if (d.gives_pp && d.pp > 150 && d.best_pp && d.pp > 1.5 * d.best_pp) warn(T.much_pp.replace('{best}', num(Number(d.best_pp).toFixed(0))), 'danger');
    if (!d.ranked) warn(T.unranked, 'warning');
    if (d.lazer) { const n = document.createElement('div'); n.className = 'text-muted small mt-2'; n.textContent = T.guessed; table.after(n); }
  }).catch(e => { loading.textContent = T.error.replace('{why}', e.message); });
})();
</script>
