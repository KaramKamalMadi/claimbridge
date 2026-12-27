create table claim_key (
    key         text        primary key,
    claim_id    uuid        not null,
    received_at timestamptz not null
);

create index claim_key_received_at_idx on claim_key (received_at);
