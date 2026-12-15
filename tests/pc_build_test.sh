#!/usr/bin/env bash
# Testa build_pc.sh com um "gh" falso: envio, espera, download do resultado e falha do build.
set -u
SCRIPT="$(cd "$(dirname "$0")/.." && pwd)/assets/termux/build_pc.sh"
T="$(mktemp -d)"; export HOME="$T/home" REMOTE="$T/remote.git" GIT_CONFIG_NOSYSTEM=1 FAKE_RESULT=exe FAKE_WATCH=0 FAKE_FLAG="$T/flag"
mkdir -p "$HOME/storage/downloads" "$T/bin" "$T/src/.github/workflows" "$T/src/.solardroid"
echo 'print(1)' > "$T/src/main.lua"
echo 'name: x' > "$T/src/.github/workflows/solardroid-pc.yml"
echo '# x' > "$T/src/.solardroid/build-windows.ps1"
(cd "$T/src" && zip -qr "$T/e.zip" . .github .solardroid 2>/dev/null || python3 - "$T" <<'PY'
import sys,zipfile,os
t=sys.argv[1]; z=zipfile.ZipFile(t+'/e.zip','w')
for r,_,fs in os.walk(t+'/src'):
    for f in fs:
        p=os.path.join(r,f); z.write(p,os.path.relpath(p,t+'/src'))
z.close()
PY
)
cat > "$T/bin/gh" <<'GH'
#!/usr/bin/env bash
case "$1 $2" in
  "auth status") echo "  - Token scopes: 'repo', 'workflow'"; exit 0;;
  "auth setup-git") exit 0;;
  "api user") case "$3" in .login) echo teste;; *) echo 1;; esac;;
  "repo view") [ -d "$REMOTE" ] || exit 1; echo "file://${REMOTE%.git}";;
  "repo create") git init -q --bare "$REMOTE" && git remote add origin "$REMOTE" && git push -q -u origin HEAD;;
  "run list") if [ -e "$FAKE_FLAG" ]; then echo 4243; else echo 4242; fi;;
  "run view") echo "https://github.com/teste/jogo/actions/runs/4242";;
  "run watch") exit "$FAKE_WATCH";;
  "run download") while [ $# -gt 0 ]; do [ "$1" = "-D" ] && D="$2"; shift; done
    printf '%s\nArquivo: jogo-windows-exe.zip\n' "$FAKE_RESULT" > "$D/RESULTADO.txt"; echo z > "$D/jogo-windows-exe.zip";;
  "workflow run") touch "$FAKE_FLAG";;
esac
GH
chmod +x "$T/bin/gh"; export PATH="$T/bin:$PATH"
fail() { echo "FALHOU: $1"; rm -rf "$T"; exit 1; }
run() { rm -f "$FAKE_FLAG"; cp "$T/e.zip" "$T/x.zip"; bash "$SCRIPT" "$T/x.zip" "$1" "teste" private 0; }

run jogo >"$T/log" 2>&1 || { cat "$T/log"; fail "build com sucesso"; }
git -C "$REMOTE" ls-tree -r --name-only main | grep -qx ".github/workflows/solardroid-pc.yml" || fail "workflow não chegou ao repositório"
git -C "$REMOTE" ls-tree -r --name-only main | grep -qx ".solardroid/build-windows.ps1" || fail "script do Windows não chegou"
[ -f "$HOME/storage/downloads/SolarDroid/jogo-pc/jogo-windows-exe.zip" ] || { cat "$T/log"; fail "resultado não foi baixado"; }
grep -q "resultado: exe" "$HOME/solardroid-last-build.txt" || fail "status não gravado"
grep -q "Saiu o .exe" "$T/log" || fail "mensagem do .exe"

FAKE_RESULT=portatil run jogo >"$T/log" 2>&1 || { cat "$T/log"; fail "segundo build"; }
grep -q "Nada mudou" "$T/log" || fail "deveria avisar que nada mudou"
grep -q "pacote portátil" "$T/log" || fail "mensagem do portátil"

FAKE_WATCH=1 run jogo >"$T/log" 2>&1 && fail "build que falha deveria sair com erro"
grep -q "resultado: falhou" "$HOME/solardroid-last-build.txt" || fail "falha não registrada"
run '../x' >/dev/null 2>&1 && fail "aceitou nome perigoso"
echo "script de build para PC: ok"
rm -rf "$T"
