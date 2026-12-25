<#-- 0-3 normal, 4-6 relax, 8 autopilot, 12-15 cheat, 16-18 cheat + relax. A chosen one clicked again goes back to normal. -->
<#assign gameMode = (mode == 999)?then(0, mode % 4)>
<#macro variant name first available>
        <#local chosen = mode != 999 && mode gte first && mode lt first + 4>
        <button type="button" onclick="selectParam('mode', ${chosen?then(gameMode, first + gameMode)?c})"
            class="btn btn-${chosen?then('primary', 'secondary')}" <#if !available>disabled</#if>>${name}</button>
</#macro>
<div
    class="my-2 col-12 col-md-auto my-lg-0 col-auto d-flex align-items-center justify-content-center">
    <div class="btn-group flex-wrap" role="group" aria-label="Relax, Autopilot, Cheat">
        <@variant name="Relax" first=4 available=gameMode != 3/>
        <@variant name="AutoPilot" first=8 available=gameMode == 0/>
        <#if cheatModes?? && lazerVisible?? && lazerVisible>
        <@variant name="Cheat" first=12 available=true/>
        <@variant name="Cheat + Relax" first=16 available=gameMode != 3/>
        </#if>
    </div>
</div>
