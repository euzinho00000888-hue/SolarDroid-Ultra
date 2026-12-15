package com.mkapp.solardroid;

/** Modelos de projeto e trechos de código prontos. Java puro. */
public final class Templates {

    public static final String[] NAMES = {"Olá mundo", "Jogo de toques", "Física (bolinhas)", "Desvie dos blocos"};

    public static String mainLua(int index) {
        switch (index) {
            case 1: return CLICKER;
            case 2: return PHYSICS;
            case 3: return DODGE;
            default: return HELLO;
        }
    }

    public static String configLua(boolean landscape) {
        return "application =\n{\n    content =\n    {\n"
            + "        width = " + (landscape ? 480 : 320) + ",\n"
            + "        height = " + (landscape ? 320 : 480) + ",\n"
            + "        scale = \"letterbox\",\n        fps = 60,\n"
            + "    },\n}\n\n"
            + "solarDroid =\n{\n"
            + "    orientation = \"" + (landscape ? "landscape" : "portrait") + "\", -- portrait ou landscape\n"
            + "    immersive = false, -- true esconde as barras do Android\n"
            + "    permissions = {}, -- ex: {\"android.permission.VIBRATE\"}\n"
            + "}\n";
    }

    private static final String HELLO =
        "display.setDefault(\"background\", 0.05, 0.05, 0.1)\n\n"
        + "local titulo = display.newText(\"Olá, SolarDroid!\", display.contentCenterX, display.contentCenterY, native.systemFont, 22)\n\n"
        + "local bola = display.newCircle(display.contentCenterX, display.contentCenterY + 80, 30)\n"
        + "bola:setFillColor(1, 0.7, 0.33)\n"
        + "transition.to(bola, {y = bola.y + 40, time = 600, iterations = -1, transition = easing.continuousLoop})\n"
        + "print(\"Projeto iniciado\")\n";

    private static final String CLICKER =
        "local pontos = 0\n"
        + "local texto = display.newText(\"0\", display.contentCenterX, 70, native.systemFontBold, 48)\n\n"
        + "local alvo = display.newCircle(display.contentCenterX, display.contentCenterY, 60)\n"
        + "alvo:setFillColor(0.4, 0.7, 1)\n\n"
        + "alvo:addEventListener(\"tap\", function()\n"
        + "    pontos = pontos + 1\n"
        + "    texto.text = pontos\n"
        + "    alvo.xScale, alvo.yScale = 0.8, 0.8\n"
        + "    transition.to(alvo, {xScale = 1, yScale = 1, time = 150})\n"
        + "    return true\n"
        + "end)\n";

    private static final String PHYSICS =
        "local physics = require(\"physics\")\n"
        + "physics.start()\n\n"
        + "local chao = display.newRect(display.contentCenterX, display.contentHeight - 10, display.contentWidth, 20)\n"
        + "physics.addBody(chao, \"static\")\n\n"
        + "local function soltar(event)\n"
        + "    if event.phase == \"began\" then\n"
        + "        local bola = display.newCircle(event.x, event.y, math.random(10, 24))\n"
        + "        bola:setFillColor(math.random(), math.random(), 1)\n"
        + "        physics.addBody(bola, \"dynamic\", {radius = bola.path.radius, bounce = 0.6})\n"
        + "    end\n"
        + "    return true\n"
        + "end\n\n"
        + "Runtime:addEventListener(\"touch\", soltar)\n";

    private static final String DODGE =
        "local jogador = display.newRect(display.contentCenterX, display.contentHeight - 50, 40, 40)\n"
        + "jogador:setFillColor(0.5, 0.85, 0.56)\n"
        + "local pontos, vivo, blocos = 0, true, {}\n"
        + "local placar = display.newText(\"0\", display.contentCenterX, 30, native.systemFontBold, 28)\n\n"
        + "Runtime:addEventListener(\"touch\", function(e)\n"
        + "    if vivo then jogador.x = e.x end\n"
        + "end)\n\n"
        + "timer.performWithDelay(600, function()\n"
        + "    if not vivo then return end\n"
        + "    local b = display.newRect(math.random(20, display.contentWidth - 20), -20, 30, 30)\n"
        + "    b:setFillColor(1, 0.42, 0.42)\n"
        + "    blocos[#blocos + 1] = b\n"
        + "end, 0)\n\n"
        + "Runtime:addEventListener(\"enterFrame\", function()\n"
        + "    if not vivo then return end\n"
        + "    for i = #blocos, 1, -1 do\n"
        + "        local b = blocos[i]\n"
        + "        b.y = b.y + 4\n"
        + "        if math.abs(b.x - jogador.x) < 35 and math.abs(b.y - jogador.y) < 35 then\n"
        + "            vivo = false\n"
        + "            placar.text = \"Fim: \" .. pontos\n"
        + "        elseif b.y > display.contentHeight + 20 then\n"
        + "            b:removeSelf()\n"
        + "            table.remove(blocos, i)\n"
        + "            pontos = pontos + 1\n"
        + "            placar.text = pontos\n"
        + "        end\n"
        + "    end\n"
        + "end)\n";

    public static final String[][] SNIPPETS = {
        {"Texto", "local texto = display.newText(\"Texto\", display.contentCenterX, display.contentCenterY, native.systemFont, 20)\n"},
        {"Retângulo", "local ret = display.newRect(display.contentCenterX, display.contentCenterY, 100, 50)\n"},
        {"Círculo", "local circulo = display.newCircle(display.contentCenterX, display.contentCenterY, 30)\n"},
        {"Imagem", "local img = display.newImageRect(\"imagem.png\", 64, 64)\nimg.x, img.y = display.contentCenterX, display.contentCenterY\n"},
        {"Toque", "objeto:addEventListener(\"tap\", function(event)\n    print(\"tocou\")\n    return true\nend)\n"},
        {"Animação", "transition.to(objeto, {x = 100, y = 100, time = 500})\n"},
        {"Timer", "timer.performWithDelay(1000, function()\n    print(\"1 segundo\")\nend, 0)\n"},
        {"Loop de jogo", "Runtime:addEventListener(\"enterFrame\", function()\n    \nend)\n"},
        {"Física", "local physics = require(\"physics\")\nphysics.start()\nphysics.addBody(objeto, \"dynamic\")\n"},
        {"Som", "local som = audio.loadSound(\"som.wav\")\naudio.play(som)\n"},
        {"Botão (widget)", "local widget = require(\"widget\")\nlocal botao = widget.newButton({\n    label = \"Jogar\",\n    x = display.contentCenterX,\n    y = display.contentCenterY,\n    onRelease = function() print(\"jogar\") end,\n})\n"},
        {"Plugins nativos (build.settings)", "plugins =\n{\n    [\"plugin.nome\"] =\n    {\n        publisherId = \"com.autor\",\n        supportedPlatforms =\n        {\n            android = { url = \"https://exemplo.com/plugin.nome-android.tgz\" },\n        },\n    },\n}\n"},
        {"Salvar pontos", "local caminho = system.pathForFile(\"pontos.txt\", system.DocumentsDirectory)\nlocal arquivo = io.open(caminho, \"w\")\narquivo:write(tostring(pontos))\nio.close(arquivo)\n"},
    };
}
