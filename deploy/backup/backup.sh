#!/bin/sh
# Faz um pg_dump de cada banco todo dia em BACKUP_HORA (fuso TZ), guarda em /backups e, se BACKUP_DESTINO estiver
# preenchido (ex.: fora:performa-backups), envia para fora da VPS com o rclone.
#
#   backup.sh          fica rodando e faz o backup todo dia (é o que o container faz)
#   backup.sh agora    faz um backup na hora e sai
#
# Arquivos: /backups/AAAA-MM-DD_HHMM/{performa_auth,performa_core}.dump (formato custom do pg_dump, comprimido).
set -eu

BANCOS="performa_auth performa_core"
HORA="${BACKUP_HORA:-03:00}"

log() { echo "$(date '+%Y-%m-%d %H:%M:%S') backup: $*"; }

fazer_backup() {
  pasta="/backups/$(date +%Y-%m-%d_%H%M)"
  mkdir -p "$pasta.parcial"
  for banco in $BANCOS; do
    pg_dump --format=custom --compress=9 --no-owner --dbname="$banco" --file="$pasta.parcial/$banco.dump"
  done
  # Só ganha o nome definitivo quando os dois dumps terminaram: uma pasta sem ".parcial" está sempre completa.
  mv "$pasta.parcial" "$pasta"
  log "ok: $pasta ($(du -sh "$pasta" | cut -f1))"

  find /backups -mindepth 1 -maxdepth 1 -type d -mtime "+${BACKUP_DIAS_NA_VPS:-7}" -exec rm -rf {} +
  find /backups -mindepth 1 -maxdepth 1 -type d -name '*.parcial' -mmin +120 -exec rm -rf {} +

  if [ -n "${BACKUP_DESTINO:-}" ]; then
    rclone copy "$pasta" "$BACKUP_DESTINO/$(basename "$pasta")"
    rclone delete --min-age "${BACKUP_DIAS_FORA:-30}d" "$BACKUP_DESTINO" || log "aviso: não apagou as cópias antigas fora da VPS"
    rclone rmdirs --leave-root "$BACKUP_DESTINO" 2>/dev/null || true
    log "enviado para $BACKUP_DESTINO"
  else
    log "AVISO: BACKUP_DESTINO vazio; o backup ficou só na VPS"
  fi
}

if [ "${1:-}" = "agora" ]; then
  fazer_backup
  exit 0
fi

log "agendado todo dia às $HORA (TZ=${TZ:-UTC})"
while true; do
  if [ "$(date +%H:%M)" = "$HORA" ]; then
    fazer_backup || log "ERRO: o backup falhou"
    sleep 60
  fi
  sleep 30
done
