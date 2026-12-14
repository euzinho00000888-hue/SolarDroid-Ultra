#!/usr/bin/env bash
# Rode no Termux, dentro desta pasta: sobe o código para o SEU GitHub, espera o APK e baixa.
set -e
pkg install -y git gh >/dev/null
gh auth status >/dev/null 2>&1 || gh auth login
gh auth status 2>&1 | grep -q "'workflow'" || gh auth refresh -h github.com -s workflow
gh auth setup-git
[ -d .git ] || { git init -q; git symbolic-ref HEAD refs/heads/main; }
git config user.name >/dev/null || git config user.name "$(gh api user -q .login)"
git config user.email >/dev/null || git config user.email "$(gh api user -q .id)+$(gh api user -q .login)@users.noreply.github.com"
git add -A
git diff --cached --quiet || git commit -qm "SolarDroid Ultra"
if git remote get-url origin >/dev/null 2>&1; then
  git push -u origin main
else
  gh repo create SolarDroid-Ultra --public --source=. --remote=origin --push
fi
echo "Esperando o GitHub compilar..."
sleep 10
ID="$(gh run list --commit "$(git rev-parse HEAD)" --limit 1 --json databaseId -q '.[0].databaseId')"
[ -n "$ID" ] || { echo "A compilação ainda não apareceu. Veja com: gh run list"; exit 1; }
gh run watch "$ID" --exit-status || { gh run view "$ID" --log-failed | tail -40; exit 1; }
DEST="$HOME/storage/downloads"; [ -d "$DEST" ] || DEST="$PWD"
rm -f "$DEST/SolarDroid-Ultra.apk"
gh run download "$ID" -n SolarDroid-Ultra -D "$DEST"
echo "APK em: $DEST/SolarDroid-Ultra.apk"
