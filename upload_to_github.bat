@echo off
setlocal enabledelayedexpansion

echo ===================================================
echo   Bug Passport - Push Entire Project to GitHub
echo ===================================================
echo.

:: 1. Verify Git availability
where git >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Git is not installed or not in your system PATH!
    echo Please install Git for Windows from https://git-scm.com/
    pause
    exit /b 1
)

:: 2. Initialize Git repo if missing
if not exist ".git" (
    echo [INIT] Initializing local Git repository on branch main...
    git init -b main
    if errorlevel 1 (
        echo [ERROR] Failed to initialize Git repository.
        pause
        exit /b 1
    )
)

:: 3. Ask user for their GitHub Repository URL
echo Enter your GitHub Repository URL (for example: https://github.com/Mohit007Jahan/Bug-Passport.git)
set /p REPO_URL="Repository URL [Press Enter for https://github.com/Mohit007Jahan/Bug-Passport.git]: "

if "%REPO_URL%"=="" (
    set "REPO_URL=https://github.com/Mohit007Jahan/Bug-Passport.git"
)

echo.
echo Target Repository: %REPO_URL%
echo.

:: 4. Configure Git settings, branch, and remote
echo [1/4] Configuring Git network buffer, branch main, and origin remote...
git config http.postBuffer 524288000
git config http.lowSpeedLimit 0
git config http.lowSpeedTime 999999
git branch -M main

git remote remove origin >nul 2>&1
git remote add origin "%REPO_URL%"
if errorlevel 1 (
    echo [ERROR] Could not configure remote origin: %REPO_URL%
    pause
    exit /b 1
)

:: 5. Stage and commit any local changes
echo [2/4] Staging project files (git add -A)...
git add -A
if errorlevel 1 (
    echo [ERROR] Failed to stage project files.
    pause
    exit /b 1
)

git diff --cached --quiet
if errorlevel 1 (
    echo [3/4] Committing staged changes...
    git commit -m "chore: update Bug Passport repository"
    if errorlevel 1 (
        echo [ERROR] Git commit failed.
        pause
        exit /b 1
    )
) else (
    echo [3/4] Working tree already committed. Skipping new commit.
)

:: 6. Push to GitHub
echo [4/4] Pushing entire branch 'main' to GitHub...
git push -u origin main
if errorlevel 1 (
    echo.
    echo [WARN] Standard push was rejected (this happens if GitHub initialized the repo with a placeholder README).
    set /p FORCE_CONFIRM="Overwrite remote placeholder history with your full local 'main' branch? (y/N): "
    if /I "!FORCE_CONFIRM!"=="y" (
        git push -u origin main --force
        if errorlevel 1 (
            echo [ERROR] Force push failed. Check authentication / repository permissions for %REPO_URL%.
            pause
            exit /b 1
        )
    ) else (
        echo [ABORTED] Push cancelled. Nothing on GitHub was overwritten.
        pause
        exit /b 1
    )
)

echo.
echo ===================================================
echo   SUCCESS! Entire Bug Passport Project Uploaded!
echo ===================================================
echo View your repository now at:
echo   %REPO_URL%
echo.
pause
