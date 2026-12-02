-- A aplicação conecta com um papel sem privilégios de dono, para que o Row Level Security valha também para ela.
-- As migrações rodam com o usuário dono (spring.flyway.user); o papel da aplicação vem dos placeholders.
do $$
begin
    if not exists (select from pg_roles where rolname = '${appUser}') then
        execute format('create role %I login password %L', '${appUser}', '${appPassword}');
    end if;
end
$$;
