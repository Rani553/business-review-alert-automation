package com.reviewalert.scheduler;

import java.util.List;

import com.reviewalert.business.Business;

/** The businesses the hourly job must check. Paused businesses are not in it. */
public interface ActiveBusinessSource {

    List<Business> active();
}
