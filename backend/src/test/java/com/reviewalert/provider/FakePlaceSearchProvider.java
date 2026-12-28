package com.reviewalert.provider;

import java.util.ArrayList;
import java.util.List;

/** A place search for tests: returns what the test gives it, or fails on demand. Never touches the network. */
public final class FakePlaceSearchProvider implements PlaceSearchProvider {

    public List<PlaceResult> results = new ArrayList<>();
    public RuntimeException failure;
    public int calls;
    public String lastQuery;

    @Override
    public List<PlaceResult> search(String query) {
        calls++;
        lastQuery = query;
        if (failure != null) {
            throw failure;
        }
        return results;
    }

    public void reset() {
        results = new ArrayList<>();
        failure = null;
        calls = 0;
        lastQuery = null;
    }
}
