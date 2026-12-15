#!/bin/sh
# Restaura os dois bancos a partir de uma pasta de backup. APAGA os dados atuais desses bancos.
# Pare antes os serviços que usam o banco (ver docs/producao-vps.md, "Restaurar um backup").
#
#   restaurar.sh /backups/2026-12-15_0300
#   restaurar.sh fora:performa-backups/2026-12-15_0300     (baixa de fora da VPS primeiro)
set -eu

origem="${1:?informe a pasta do backup}"
if [ ! -d "$origem" ]; then
  destino="/backups/restaurar-$(date +%s)"
  rclone copy "$origem" "$destino"
  origem="$destino"
fi

for banco in performa_auth performa_core; do
  [ -f "$origem/$banco.dump" ] || { echo "Falta $origem/$banco.dump"; exit 1; }
done

for banco in performa_auth performa_core; do
  echo "Restaurando $banco de $origem ..."
  pg_restore --clean --if-exists --no-owner --role="$banco" --single-transaction \
    --dbname="$banco" "$origem/$banco.dump"
done
echo "Pronto. Suba os serviços de novo."
