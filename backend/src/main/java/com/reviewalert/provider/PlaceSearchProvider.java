package com.reviewalert.provider;

import java.util.List;

/** Finds places on Google Maps by text, so an owner can pick the right one. Every call may cost a real search. */
public interface PlaceSearchProvider {

    /**
     * @return up to 5 places, best match first; empty when nothing was found
     * @throws PlaceSearchException when the search could not be done
     */
    List<PlaceResult> search(String query);
}
