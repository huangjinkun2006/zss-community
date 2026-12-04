#!/bin/bash
# 掌上求生 iOS 原生版 - 实时聊天版 覆盖安装脚本
# 用法: 手机USB连Mac并越狱(iproxy 2222 22 常驻)后, Mac上执行 bash install_ios_realtime.sh
set -e
IPA_DIR="$(cd "$(dirname "$0")" && pwd)"
echo "1/4 上传 app 到手机..."
scp -P 2222 -o StrictHostKeyChecking=no -o PreferredAuthentications=password -o PubkeyAuthentication=no \
  "$IPA_DIR/ZSSStats.app.tar.gz" mobile@localhost:/tmp/ <<<"541324" 2>/dev/null || \
scp -P 2222 -o StrictHostKeyChecking=no "$IPA_DIR/ZSSStats.app.tar.gz" mobile@localhost:/tmp/
echo "2/4 覆盖安装(需root)..."
ssh -p 2222 -o StrictHostKeyChecking=no -o PreferredAuthentications=password -o PubkeyAuthentication=no mobile@localhost <<'REMOTE' <<<"541324"
printf '541324\n' | sudo -S -p '' bash -c '
  killall ZSSStats 2>/dev/null || true
  rm -rf /var/jb/Applications/ZSSStats.app
  cd /tmp && tar -xzf ZSSStats.app.tar.gz
  cp -r ZSSStats.app /var/jb/Applications/
  chown -R root:wheel /var/jb/Applications/ZSSStats.app
  chmod 755 /var/jb/Applications/ZSSStats.app/ZSSStats
  uicache -p /var/jb/Applications/ZSSStats.app
  echo "安装完成"
'
REMOTE
echo "3/4 完成。到桌面点「掌上求生」图标打开即可。"
