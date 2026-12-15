# Compila um jogo do SolarDroid para PC (Windows) no GitHub Actions. Roda no Termux, em primeiro plano.
# Uso: bash build_pc.sh ZIP NOME_DO_REPO MENSAGEM private|public MANTER_ABERTO(1|0)
ZIP="$1"; NAME="$2"; MSG="$3"; VIS="$4"; KEEP="${5:-1}"
WF="solardroid-pc.yml"
STATUS="$HOME/solardroid-last-build.txt"

say() { printf '\n== %s\n' "$*"; }

finish() {
  code="$1"; shift
  [ -n "$*" ] && printf '\n%s\n' "$*"
  if [ "$KEEP" = 1 ] && [ -t 0 ]; then printf '\nAperte Enter para fechar '; read -r _; fi
  exit "$code"
}

record() { # resultado, caminho
  { echo "projeto: $NAME"; echo "repositorio: ${URL:-?}"; echo "execucao: ${RUNURL:-?}"
    echo "resultado: $1"; echo "pasta: ${2:-}"; echo "quando: $(date '+%Y-%m-%d %H:%M')"; } > "$STATUS"
}

case "$NAME" in ""|.|..|*[!A-Za-z0-9._-]*) finish 2 "ERRO: nome de repositório inválido: $NAME";; esac
case "$VIS" in private|public) ;; *) VIS=private;; esac

say "Conferindo as ferramentas"
for tool in git gh unzip; do
  command -v "$tool" >/dev/null 2>&1 || { echo "Instalando $tool..."; pkg install -y "$tool" || finish 3 "ERRO: não consegui instalar $tool"; }
done
[ -r "$ZIP" ] || finish 4 "ERRO: o Termux não consegue ler $ZIP. Rode: termux-setup-storage"

gh auth status >/dev/null 2>&1 || { say "Entrando no GitHub"; gh auth login -h github.com -p https -w -s workflow || finish 5 "ERRO: login cancelado"; }
if ! gh auth status 2>&1 | grep -q workflow; then
  say "O GitHub precisa liberar o escopo workflow"
  gh auth refresh -h github.com -s workflow || finish 5 "ERRO: sem o escopo workflow não dá para enviar o arquivo do Actions"
fi
gh auth setup-git || finish 5 "ERRO: gh auth setup-git falhou"

say "Preparando o projeto"
DIR="$HOME/solardroid-projects/$NAME"
mkdir -p "$DIR" || finish 6 "ERRO: não consegui criar $DIR"
# espelha o projeto do app: apaga tudo menos o histórico do git
find "$DIR" -mindepth 1 -maxdepth 1 ! -name .git -exec rm -rf {} +
unzip -qo "$ZIP" -d "$DIR" || finish 7 "ERRO: zip corrompido"
cd "$DIR" || finish 6 "ERRO: não consegui abrir $DIR"
[ -f .github/workflows/$WF ] || finish 7 "ERRO: o zip não trouxe o arquivo do Actions"

[ -d .git ] || { git init -q && git symbolic-ref HEAD refs/heads/main; } || finish 8 "ERRO: git init falhou"
if ! git config user.name >/dev/null; then
  LOGIN="$(gh api user -q .login)" || finish 9 "ERRO: não consegui ler sua conta do GitHub"
  git config user.name "$LOGIN"
  git config user.email "$(gh api user -q .id)+$LOGIN@users.noreply.github.com"
fi

NEW=0
git add -A
if git diff --cached --quiet; then
  echo "Nada mudou desde o último envio."
else
  git commit -q -m "$MSG" || finish 10 "ERRO: commit falhou"
  NEW=1
fi

say "Enviando para o GitHub"
if git remote get-url origin >/dev/null 2>&1; then
  git push -u origin HEAD || finish 11 "ERRO: o GitHub recusou o envio (o repositório tem mudanças que não estão aqui?). Nada foi sobrescrito."
elif gh repo view "$NAME" >/dev/null 2>&1; then
  git remote add origin "$(gh repo view "$NAME" --json url -q .url).git"
  git push -u origin HEAD || { git remote remove origin; finish 11 "ERRO: já existe um repositório '$NAME' com outro conteúdo. Escolha outro nome. Nada foi sobrescrito."; }
else
  gh repo create "$NAME" "--$VIS" --source=. --remote=origin --push || finish 12 "ERRO: não consegui criar o repositório"
fi
rm -f "$ZIP"
SHA="$(git rev-parse HEAD)"
URL="$(gh repo view --json url -q .url 2>/dev/null || git remote get-url origin)"
echo "Repositório: $URL"

say "Esperando o GitHub iniciar a compilação"
ID=""
if [ "$NEW" = 1 ]; then
  for _ in $(seq 1 30); do
    ID="$(gh run list --workflow "$WF" --json databaseId,headSha -q ".[] | select(.headSha==\"$SHA\") | .databaseId" 2>/dev/null | head -1)"
    [ -n "$ID" ] && break
    sleep 3
  done
fi
if [ -z "$ID" ]; then
  echo "Disparando uma compilação nova..."
  OLD="$(gh run list --workflow "$WF" --limit 1 --json databaseId -q '.[0].databaseId' 2>/dev/null)"
  gh workflow run "$WF" || finish 13 "ERRO: não consegui disparar o workflow. Veja se o Actions está ligado no repositório."
  for _ in $(seq 1 30); do
    sleep 3
    ID="$(gh run list --workflow "$WF" --limit 1 --json databaseId -q '.[0].databaseId' 2>/dev/null)"
    [ -n "$ID" ] && [ "$ID" != "$OLD" ] && break
    ID=""
  done
fi
[ -n "$ID" ] || { record "nao iniciou"; finish 14 "ERRO: a compilação não apareceu. Veja: gh run list"; }
RUNURL="$(gh run view "$ID" --json url -q .url 2>/dev/null)"

say "Compilando no Windows do GitHub (de 5 a 15 minutos)"
echo "Acompanhe também em: $RUNURL"
if ! gh run watch "$ID" --exit-status --interval 10; then
  say "A compilação falhou. Fim do log:"
  gh run view "$ID" --log-failed 2>&1 | tail -60
  record "falhou"
  finish 15 "Falhou. Detalhes: $RUNURL"
fi

say "Baixando o resultado"
DEST="$HOME/storage/downloads"; [ -d "$DEST" ] || DEST="$HOME"
OUT="$DEST/SolarDroid/$NAME-pc"
rm -rf "$OUT"; mkdir -p "$OUT"
gh run download "$ID" -n jogo-windows -D "$OUT" || { record "sem arquivo"; finish 16 "ERRO: não consegui baixar o resultado. Veja: $RUNURL"; }

RES="$(head -1 "$OUT/RESULTADO.txt" 2>/dev/null)"
record "${RES:-desconhecido}" "$OUT"
say "PRONTO"
case "$RES" in
  exe) echo "Saiu o .exe de verdade." ;;
  portatil) echo "Saiu um pacote portátil (jogo + executor do Solar2D). Não foi possível gerar um .exe único." ;;
  so-projeto) echo "O GitHub não conseguiu instalar o Solar2D; só o projeto foi empacotado." ;;
  *) echo "Resultado: ${RES:-desconhecido}" ;;
esac
tail -n +2 "$OUT/RESULTADO.txt" 2>/dev/null
echo
echo "Arquivos em: $OUT"
ls -l "$OUT" | tail -n +2
finish 0 ""
