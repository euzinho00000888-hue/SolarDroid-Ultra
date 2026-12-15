# SolarDroid Ultra

IDE de jogos Solar2D/Corona que roda no Android. Versão melhorada do
[SolarDroid](https://github.com/Nandazdev2/SolarDroid) de Nandazdev2 (licença MIT).

## Como gerar o APK (pelo Termux)

O zip traz o código-fonte. O GitHub Actions (`.github/workflows/build.yml`) compila o APK,
sem custo em repositório público. Passo a passo completo em [TUTORIAL-TERMUX.md](TUTORIAL-TERMUX.md).

```bash
termux-setup-storage          # uma vez
pkg install -y unzip
cd ~
unzip -o storage/downloads/SolarDroid-Ultra-v2.zip
cd SolarDroid-Ultra
bash compilar-no-github.sh
```

O APK aparece em Download. Num PC com Android SDK: `ANDROID_HOME=... bash build.sh`.

O app instala **ao lado** do SolarDroid antigo (pacote `com.mkapp.solardroid.ultra`), sem apagar nada.
Os projetos do app antigo não passam sozinhos: copie o código ou importe um zip.

## Configurar o Termux para o app (uma vez)

No app: Terminal > Configurar (copia o comando), cole no Termux. Depois toque em "Login GitHub".
Aceite a permissão do Termux quando o app pedir. Use o Termux do F-Droid ou do GitHub.

## Novidades

**Interface:** tema escuro novo, cartões de projeto, busca, barras de ferramentas.

**Editor:** cores de sintaxe, números de linha, recuo automático, desfazer/refazer, buscar e trocar,
barra de símbolos, trechos prontos, seletor de cor, zoom, salvamento automático,
aviso de `end`/parêntese faltando e botão "Ver erro" que vai até a linha.

**Projetos:** 4 modelos, retrato ou paisagem, duplicar, renomear, importar zip, cópias de segurança.

**PC:** "Exportar para PC" gera em Download/SolarDroid um zip com `build.settings`, instruções e
`abrir-no-pc.bat`. Para gerar o jogo de PC sem ter um PC, use **Compilar para PC** (abaixo).

## Novidades da versão 3.0

**Assistente IA (OpenRouter, sua própria chave).** Ajustes > Assistente IA: cole a chave de openrouter.ai/keys,
toque em Testar e escolha o modelo (há filtro de gratuitos). No editor, o ícone de estrela abre a conversa. A IA
recebe a lista de arquivos, o texto dos `.lua`, o arquivo aberto e o fim do console, e devolve arquivos inteiros.
Você vê cada um, toca em Aplicar (antes disso o app guarda uma cópia, então existe Desfazer) ou Aplicar e rodar.
"Corrigir com IA" na barra do console manda o erro direto. Na lista de projetos, "Criar com IA" faz um jogo do zero.
A chave fica só no aparelho (não entra em zip, cópia ou GitHub).

**Compilar para PC.** Menu do projeto > Compilar para PC. O Termux envia o projeto para um repositório seu, o GitHub
Actions instala o Solar2D num Windows e compila, e o resultado volta para Download/SolarDroid/NOME-pc. Precisa de
Termux com `git`, `gh` e login no GitHub (Ajustes > Termux e GitHub > Entrar no GitHub faz tudo). O workflow tenta
gerar o `.exe` com o CoronaBuilder; se o Solar2D não gerar, entrega um pacote portátil (jogo + executor + `Jogar.bat`).
O app diz qual dos dois saiu.

**Nova categoria Ajustes** (IA, Editor, Compilar para PC, Termux e GitHub), **ícones próprios** desenhados em código
(sem emoji), menus agrupados por categoria, **Verificar projeto** (sintaxe de todos os .lua, imagens e sons que não
existem, maiúsculas trocadas, módulos que faltam), compartilhar zip e cópia automática antes de rodar.

**GitHub:** "Enviar para o GitHub" usa o seu Termux (`git` + `gh`). Cria o repositório (privado por
padrão) ou atualiza. Nunca usa push forçado. A pasta `~/solardroid-projects/<nome>` é um espelho
do projeto do app: não edite direto nela.

**APK dos jogos:** ícone (`icon.png`), permissões do `config.lua`, número de versão automático,
APK menor e botão Instalar consertado.

## Novidades da versão 3.1: plugins nativos (.so)

Declare o plugin no `build.settings` do projeto, no formato do Solar2D:

```lua
settings =
{
    plugins =
    {
        ["plugin.s3d"] =
        {
            publisherId = "com.kan98",
            supportedPlatforms =
            {
                android =
                {
                    url = "https://github.com/kan6868/solar3d/releases/download/v0.12.1/plugin.s3d-android.tgz"
                }
            }
        }
    }
}
```

No código, `local s3d = require("plugin.s3d")`.

- **Rodar:** o app baixa o `.tgz` (uma vez, fica em cache), separa a biblioteca da arquitetura do aparelho
  (`libplugin.s3d.so`) e coloca a pasta no `package.cpath` do Lua antes de abrir o jogo.
- **Compilar APK:** as bibliotecas vão para `lib/<abi>/` dentro do APK. Se algum plugin não tiver uma
  arquitetura que o app traz (ex.: só `arm64-v8a`), essa arquitetura sai do APK e o log avisa.
- **Segurança:** plugin é código nativo, com os mesmos poderes do app. A primeira vez que uma url aparece, o app
  mostra o endereço e pergunta se pode baixar. Só `https://` é aceito. O app nunca sobrescreve as bibliotecas da engine.
- **Menu do editor > Compilar > Plugins nativos (.so):** mostra o estado de cada plugin, baixa de novo, limpa o cache
  e cria um `build.settings` de modelo. Há também um trecho pronto em Trechos.
- **Verificar projeto** avisa quando há `require("plugin.xxx")` sem o plugin declarado no `build.settings`.

Limites: só bibliotecas `.so` são usadas (plugins com código Java, `.jar`, não são suportados). Depois de trocar a
versão de um plugin, use "Limpar cache" e feche o jogo por completo, porque o Android mantém a biblioteca carregada
enquanto o app estiver aberto.

## Correções em relação ao original

- Instalar o APK gerado falhava (`file://` é proibido desde o Android 7).
- Em celular 64 bits faltava o `aapt2` no APK publicado no repositório.
- `print()` não aparecia no console.
- O APK dos jogos saía sem as bibliotecas `widget` e sem compressão.
- Falha ao abrir um arquivo podia gravar um arquivo vazio por cima.

## Limites

- Plugins nativos: `bash tests/run.sh` testa o `build.settings`, o `.tgz` e a detecção de arquitetura; o download e o
  carregamento do `.so` só podem ser testados no aparelho.
- `assets/tools/android.jar` foi reduzido ao que o `aapt2` usa no celular (manifest e tabela de recursos).
  A compilação do app usa o `android.jar` do SDK.

- A chave em `assets/tools/solardroid.keystore` é pública (senha no código). Serve para testar;
  para publicar numa loja use uma chave sua.
- `bash tests/run.sh` testa no PC o verificador de Lua, a exportação, o protocolo da IA, o verificador de projeto e os scripts do Termux (envio e build para PC).
  As telas Android, o Termux real e o build do APK precisam ser testados no aparelho.
