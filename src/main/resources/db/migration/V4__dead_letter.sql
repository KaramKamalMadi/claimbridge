create table dead_letter (
    id                 bigserial primary key,
    claim_id           uuid        not null,
    correlation_id     text,
    source             text        not null,
    external_reference text,
    topic              text        not null,
    payload            jsonb       not null,
    error              text        not null,
    failed_at          timestamptz not null
);

create index dead_letter_failed_at_idx on dead_letter (failed_at);
