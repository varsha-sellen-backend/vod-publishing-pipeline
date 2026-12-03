create table assets (
    id          uuid        primary key,
    title       text        not null,
    source_uri  text        not null,
    status      varchar(16) not null,
    version     bigint      not null,
    created_at  timestamptz not null,
    updated_at  timestamptz not null,
    constraint assets_status_check check (status in ('INGESTED', 'PROCESSING', 'PUBLISHED', 'FAILED'))
);

create table renditions (
    id            uuid        primary key,
    asset_id      uuid        not null references assets (id),
    resolution    varchar(8)  not null,
    width         int         not null,
    height        int         not null,
    bitrate_kbps  int         not null,
    uri           text        not null,
    created_at    timestamptz not null,
    -- the database, not the code, guarantees one rendition per resolution
    constraint renditions_asset_resolution_uk unique (asset_id, resolution)
);

-- messageIds already handled; makes redelivered messages a no-op
create table processed_messages (
    message_id    uuid        primary key,
    asset_id      uuid        not null,
    processed_at  timestamptz not null
);
