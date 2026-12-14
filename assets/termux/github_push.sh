# Envia um jogo do SolarDroid para o GitHub. Roda dentro do Termux.
# Uso: bash github_push.sh ZIP NOME_DO_REPO MENSAGEM private|public
ZIP="$1"; NAME="$2"; MSG="$3"; VIS="$4"

die() { echo "ERRO: $2"; exit "$1"; }

case "$NAME" in ""|.|..|*[!A-Za-z0-9._-]*) die 2 "nome de repositório inválido: $NAME";; esac
case "$VIS" in private|public) ;; *) VIS=private;; esac

for tool in git gh unzip; do
  command -v "$tool" >/dev/null 2>&1 || { echo "Instalando $tool..."; pkg install -y "$tool" || die 3 "não consegui instalar $tool"; }
done
[ -r "$ZIP" ] || die 4 "o Termux não consegue ler $ZIP. Abra o Termux e rode: termux-setup-storage"
gh auth status >/dev/null 2>&1 || die 5 "você não está logado. Abra o Termux e rode: gh auth login"

DIR="$HOME/solardroid-projects/$NAME"
mkdir -p "$DIR" || die 6 "não consegui criar $DIR"
# espelha o projeto do app: apaga tudo menos o histórico do git
find "$DIR" -mindepth 1 -maxdepth 1 ! -name .git -exec rm -rf {} +
unzip -qo "$ZIP" -d "$DIR" || die 7 "zip corrompido"
cd "$DIR" || die 6 "não consegui abrir $DIR"

[ -d .git ] || { git init -q && git symbolic-ref HEAD refs/heads/main; } || die 8 "git init falhou"
if ! git config user.name >/dev/null; then
  LOGIN="$(gh api user -q .login)" || die 9 "não consegui ler sua conta do GitHub"
  git config user.name "$LOGIN"
  git config user.email "$(gh api user -q .id)+$LOGIN@users.noreply.github.com"
fi
gh auth setup-git || die 9 "gh auth setup-git falhou"

git add -A
if git diff --cached --quiet; then
  echo "Nada mudou desde o último envio."
else
  git commit -q -m "$MSG" || die 10 "commit falhou"
fi

if git remote get-url origin >/dev/null 2>&1; then
  git push -u origin HEAD || die 11 "o GitHub recusou o envio (o repositório tem mudanças que não estão aqui?). Nada foi sobrescrito."
elif gh repo view "$NAME" >/dev/null 2>&1; then
  git remote add origin "$(gh repo view "$NAME" -q .url --json url).git"
  git push -u origin HEAD || { git remote remove origin; die 11 "já existe um repositório '$NAME' com outro conteúdo. Escolha outro nome. Nada foi sobrescrito."; }
else
  gh repo create "$NAME" "--$VIS" --source=. --remote=origin --push || die 12 "não consegui criar o repositório"
fi

rm -f "$ZIP"
echo "PRONTO: $(gh repo view --json url -q .url 2>/dev/null || git remote get-url origin)"
