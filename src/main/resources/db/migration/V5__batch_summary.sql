create table batch_summary (
    id            bigserial primary key,
    file_name     text        not null,
    status        text        not null,
    rows_read     integer     not null,
    accepted      integer     not null,
    review        integer     not null,
    rejected      integer     not null,
    duplicate     integer     not null,
    dead_lettered integer     not null,
    error         text,
    finished_at   timestamptz not null
);

create index batch_summary_file_name_idx on batch_summary (file_name);
