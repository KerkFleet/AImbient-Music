package com.kerkfleet.aimbientmusic.library;

/**
 * Which catalog produced an entry. Missing {@code tier} values default from
 * this source.
 */
public enum CatalogSource {

    /** {@code connection.free_pack_catalog_url}. */
    FREE_PACK,

    /** Library Pass {@code catalog_url} from account status. */
    LIBRARY_PASS
}
