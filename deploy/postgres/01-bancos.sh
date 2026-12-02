#!/bin/sh
# Cria um dono e um banco para cada serviço (ADR-0004: o Auth Server tem banco próprio).
# O dono do performa_core precisa de CREATEROLE porque a migração V1 cria o papel da aplicação (performa_app).
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<SQL
create role performa_auth login password '${AUTH_DB_PASSWORD}';
create database performa_auth owner performa_auth;
create role performa_core login createrole password '${CORE_DB_OWNER_PASSWORD}';
create database performa_core owner performa_core;
SQL
