@echo off
setlocal EnableDelayedExpansion

set "PATH=C:\Program Files\GitHub CLI;%PATH%"

cd /d "%~dp0.."

set "REPO_NAME=merchant-ai-assistant-lab"
set "GITHUB_USER=maocaja"

echo.
echo === Push to GitHub: %GITHUB_USER%/%REPO_NAME% ===
echo.

where gh >nul 2>&1 || (
    echo GitHub CLI not found. Install: winget install GitHub.cli
    exit /b 1
)

gh auth status >nul 2>&1
if errorlevel 1 (
    echo Login required. Complete authentication in the browser...
    gh auth login --hostname github.com --git-protocol https --web
    if errorlevel 1 (
        echo GitHub login failed
        exit /b 1
    )
)

git rev-parse --is-inside-work-tree >nul 2>&1
if errorlevel 1 (
    echo Not a git repository. Run from project root after git init.
    exit /b 1
)

gh repo view %GITHUB_USER%/%REPO_NAME% >nul 2>&1
if errorlevel 1 (
    echo Creating public repository %REPO_NAME%...
    gh repo create %REPO_NAME% --public --source=. --remote=origin --description "Merchant AI Assistant Lab — Spring Boot agent with RAG, Bedrock, ECS/EKS on AWS (study project)"
    if errorlevel 1 (
        echo Failed to create repository
        exit /b 1
    )
) else (
    git remote get-url origin >nul 2>&1
    if errorlevel 1 (
        git remote add origin https://github.com/%GITHUB_USER%/%REPO_NAME%.git
    )
)

echo Pushing to origin main...
git push -u origin main
if errorlevel 1 (
    echo Push failed
    exit /b 1
)

echo.
echo Done: https://github.com/%GITHUB_USER%/%REPO_NAME%
exit /b 0
