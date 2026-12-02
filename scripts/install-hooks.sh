#!/usr/bin/env bash
# ติดตั้ง git hooks ของโปรเจกต์ (รันครั้งเดียวหลัง clone)
cd "$(dirname "$0")/.." && git config core.hooksPath .githooks && chmod +x .githooks/* scripts/*.sh && echo "hooks installed (core.hooksPath=.githooks)"
