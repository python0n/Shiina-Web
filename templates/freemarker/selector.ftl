<#-- the game mode of a ranking, whichever variant it is: 5, 13 and 17 are taiko too -->
<#assign gameMode = (mode == 999)?then(0, mode % 4)>
<div class="my-2 my-lg-0 col col-auto">
    <img alt="osu!" src="/img/modes/osu.svg"
        class="sort-button <#if gameMode == 0>selected</#if>"
        value="0" onclick="selectParam('mode', 0)"></img>
    <img alt="osu!taiko" src="/img/modes/taiko.svg" class="sort-button <#if gameMode == 1>selected</#if>"
        value="1" onclick="selectParam('mode',1)"></img>
    <img alt="osu!catch" src="/img/modes/catch.svg" class="sort-button <#if gameMode == 2>selected</#if>"
        value="2" onclick="selectParam('mode', 2)"></img>
    <img alt="osu!mania" src="/img/modes/mania.svg" class="sort-button <#if gameMode == 3>selected</#if>" value="3"
        onclick="selectParam('mode', 3)"></img>
</div>