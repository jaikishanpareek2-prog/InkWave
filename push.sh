set -e
# Safe push: never rewrites remote history. Fast-forward only.
cd "$HOME/inkwave-gradle"
gh auth status 2>&1 | grep -q workflow || gh auth refresh -h github.com -s workflow
U=$(gh api user -q .login)
echo "GitHub user: $U"
if [ -f "$HOME/sdk/my.keystore" ]; then
  base64 -w0 "$HOME/sdk/my.keystore" | gh secret set KS_B64 -R "$U/inkwave"
  echo "Signing key stored as a private secret."
fi
[ -d .git ] || git init -q -b main
git config user.name "$U"
git config user.email "$U@users.noreply.github.com"
git status --short
if [ -n "$(git status --porcelain)" ]; then
  echo "These changes will be committed. Continue? [y/N]"
  read -r ANSWER
  [ "$ANSWER" = "y" ] || { echo "Stopped. Nothing was committed."; exit 1; }
  git add -A
  git diff --cached --stat
  git commit -qm "${1:-InkWave gradle build}"
else
  echo "No new changes to commit."
fi
git remote get-url origin >/dev/null 2>&1 || git remote add origin "https://github.com/$U/inkwave.git"
gh auth setup-git
BRANCH=$(git rev-parse --abbrev-ref HEAD)
if [ "$BRANCH" != "main" ]; then
  echo "Refusing to push: current branch is '$BRANCH', not main."
  exit 1
fi
git fetch -q origin main
if ! git merge-base --is-ancestor origin/main HEAD; then
  echo "Refusing to push: your main is behind or diverged from GitHub."
  echo "Run: git pull --rebase origin main   (this script never force-pushes)"
  exit 1
fi
git push -u origin main
echo "PUSHED. Next: bash ~/inkwave-gradle/get.sh"
