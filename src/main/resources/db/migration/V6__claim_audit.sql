create table claim_audit (
    id                 bigserial primary key,
    claim_id           uuid        not null,
    correlation_id     text,
    source             text        not null,
    external_reference text,
    decision           text        not null,
    reasons            text        not null,
    claim              jsonb       not null,
    published_at       timestamptz not null
);

create index claim_audit_correlation_id_idx on claim_audit (correlation_id);
create index claim_audit_claim_id_idx on claim_audit (claim_id);
