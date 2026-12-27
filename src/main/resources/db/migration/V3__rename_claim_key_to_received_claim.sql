alter table claim_key rename to received_claim;
alter table received_claim rename column key to delivery_key;
alter table received_claim rename constraint claim_key_pkey to received_claim_pkey;
alter index claim_key_received_at_idx rename to received_claim_received_at_idx;
