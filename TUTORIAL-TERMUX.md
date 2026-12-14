# Criar o APK com GitHub Actions pelo Termux

Antes: baixe `SolarDroid-Ultra-v2.zip` (fica em Download) e tenha uma conta no GitHub.

## 1. Instalar as ferramentas (uma vez)

    pkg update -y && pkg upgrade -y
    pkg install -y git gh unzip
    termux-setup-storage

Aceite a permissão de arquivos que aparecer.

## 2. Entrar na sua conta (uma vez)

    gh auth login -h github.com -p https -w -s workflow

O Termux mostra um código. Copie, aperte Enter, abra https://github.com/login/device
no navegador (se não abrir sozinho), cole o código e autorize.
O `-s workflow` é o que permite enviar o arquivo `build.yml`.

    gh auth setup-git
    gh auth status

## 3. Dizer ao git quem você é (uma vez)

    git config --global user.name "$(gh api user -q .login)"
    git config --global user.email "$(gh api user -q .id)+$(gh api user -q .login)@users.noreply.github.com"
    git config --global init.defaultBranch main

O e-mail `noreply` evita que seu e-mail de verdade apareça no repositório público.

## 4. Extrair o projeto

    cd ~
    unzip -o storage/downloads/SolarDroid-Ultra-v2.zip
    cd SolarDroid-Ultra
    ls -a .github/workflows

Deve aparecer `build.yml`. Trabalhe sempre em `~`, não dentro de `storage`.

## 5. Criar o repositório público e enviar

    git init
    git add .
    git commit -m "SolarDroid Ultra"
    gh repo create SolarDroid-Ultra --public --source=. --remote=origin --push

- `git init`: transforma a pasta num repositório
- `git add .`: separa todos os arquivos
- `git commit`: salva uma versão
- `gh repo create`: cria no GitHub e envia

## 6. Acompanhar a compilação

O envio já dispara o Actions. Espere uns segundos e rode:

    gh run list
    gh run watch

No `watch`, escolha a execução com Enter. Se disser que não há execução em andamento,
ela já terminou: veja o resultado no `gh run list`.

## 7. Baixar o APK

    gh run download -n SolarDroid-Ultra -D ~/storage/downloads

O `SolarDroid-Ultra.apk` aparece em Download. Toque nele para instalar
(o Android pede para permitir "apps desconhecidos").

## Se der erro

    gh run view --log-failed

Copie as últimas linhas e mande para quem estiver te ajudando.

## Quando mudar alguma coisa

    git add .
    git commit -m "o que mudei"
    git push

E repita os passos 6 e 7. Se já existir um APK antigo em Download, apague antes:

    rm -f ~/storage/downloads/SolarDroid-Ultra.apk

Rodar de novo sem mudar nada:

    gh workflow run build.yml

## Atalho

Os passos 5 a 7 também são feitos por `bash compilar-no-github.sh`.

## Problemas comuns

- `refusing to allow ... without workflow scope`: rode `gh auth refresh -h github.com -s workflow`
- `Name already exists`: o repositório já existe. Use
  `git remote add origin https://github.com/SEU_USUARIO/SolarDroid-Ultra.git`
  e `git push -u origin main`. Se o push for recusado, crie com outro nome.
- Se ele já existe como privado e você quer público:
  `gh repo edit --visibility public --accept-visibility-change-consequences`
