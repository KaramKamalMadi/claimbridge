-- Keys written before this migration belong to claims that were fully processed.
alter table claim_key add column confirmed boolean not null default true;
alter table claim_key alter column confirmed set default false;
