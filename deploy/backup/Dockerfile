# Backup do Postgres: pg_dump da mesma versão do servidor (17) e rclone para mandar a cópia para fora da VPS.
FROM postgres:17-alpine
RUN apk add --no-cache rclone tzdata
COPY backup.sh restaurar.sh /usr/local/bin/
RUN chmod +x /usr/local/bin/backup.sh /usr/local/bin/restaurar.sh
ENTRYPOINT ["/usr/local/bin/backup.sh"]
