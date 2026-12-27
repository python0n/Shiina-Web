<#-- the season which is on, with a link to its page and to the past ones of a player -->
<#macro seasonLine season kind query="" past=[]>
<div class="shiina-season">
    <span><i class="fa-solid fa-flag-checkered me-2" aria-hidden="true"></i><b>${t["season.number"]?replace("{n}", season.number)}</b></span>
    <span class="text-muted">${t["season.until"]?replace("{date}", season.to)}, ${t["season.days_left"]?replace("{n}", season.daysLeft?c)}</span>
    <#list past as line>
    <a href="/seasons/${kind}?season=${line.season}${query}">${t["season.number"]?replace("{n}", line.season)}<#if (line.place > 0)>: #${line.place}</#if><#if kind == "cheat"> (${line.pp}pp)<#else> (${line.nerves})</#if></a>
    </#list>
    <a href="/seasons/${kind}<#if query?has_content>?${query?remove_beginning("&")}</#if>">${t["season.all"]}</a>
</div>
</#macro>
