#!/usr/bin/env bash
# Testa o script de envio com um "gh" falso e um repositório git local no lugar do GitHub.
set -u
ZIP_SRC="$1"; SCRIPT="$(cd "$(dirname "$0")/.." && pwd)/assets/termux/github_push.sh"
T="$(mktemp -d)"; export HOME="$T/home" REMOTE="$T/remote.git" GIT_CONFIG_NOSYSTEM=1
mkdir -p "$HOME" "$T/bin"
cat > "$T/bin/gh" <<'GH'
#!/usr/bin/env bash
case "$1 $2" in
  "auth status"|"auth setup-git") exit 0;;
  "api user") case "$4" in .login) echo teste;; *) echo 1;; esac;;
  "repo view") [ -d "$REMOTE" ] || exit 1; echo "file://${REMOTE%.git}";;
  "repo create") git init -q --bare "$REMOTE" && git remote add origin "$REMOTE" && git push -q -u origin HEAD;;
esac
GH
chmod +x "$T/bin/gh"; export PATH="$T/bin:$PATH"
fail() { echo "FALHOU: $1"; rm -rf "$T"; exit 1; }
send() { cp "$ZIP_SRC" "$T/e.zip"; bash "$SCRIPT" "$T/e.zip" "$1" "${2:-teste}" private; }

send jogo >"$T/log" 2>&1 || { cat "$T/log"; fail "primeiro envio"; }
git -C "$REMOTE" ls-tree --name-only main | grep -qx main.lua || fail "main.lua não chegou"
send jogo >"$T/log" 2>&1 || fail "segundo envio"
grep -q "Nada mudou" "$T/log" || fail "deveria avisar que nada mudou"
send '../x' >/dev/null 2>&1 && fail "aceitou nome perigoso"
rm -rf "$HOME/solardroid-projects"
git clone -q "$REMOTE" "$T/outro" -b main
( cd "$T/outro" && echo x > so-no-github.txt && git add . && git -c user.name=a -c user.email=a@a commit -qm x && git push -q )
send jogo >"$T/log" 2>&1 && fail "sobrescreveu o que só existia no GitHub"
git -C "$REMOTE" ls-tree --name-only main | grep -qx so-no-github.txt || fail "arquivo remoto sumiu"
echo "script de envio: ok"
rm -rf "$T"
