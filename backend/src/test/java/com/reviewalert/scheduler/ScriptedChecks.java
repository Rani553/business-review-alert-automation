package com.reviewalert.scheduler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.springframework.test.util.ReflectionTestUtils;

import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessCheckService;
import com.reviewalert.business.CheckResult;

/**
 * A {@link BusinessCheckService} for the job tests: each business id gets a scripted result or
 * exception. By default a business gives a finished check with one alert. Every call is written to
 * {@link #events}, in order, together with the pauses that the test's fake pause adds.
 */
final class ScriptedChecks extends BusinessCheckService {

    final List<String> events = new ArrayList<>();
    private final Map<Integer, Object> script = new HashMap<>();
    private Consumer<Business> beforeEach = business -> { };

    ScriptedChecks() {
        super(null, null, null, null);
    }

    ScriptedChecks returning(int businessId, CheckResult result) {
        script.put(businessId, result);
        return this;
    }

    ScriptedChecks throwing(int businessId, RuntimeException failure) {
        script.put(businessId, failure);
        return this;
    }

    ScriptedChecks beforeEachCheck(Consumer<Business> hook) {
        this.beforeEach = hook;
        return this;
    }

    @Override
    public CheckResult check(Business business) {
        events.add("check " + business.getId());
        beforeEach.accept(business);
        Object scripted = script.getOrDefault(business.getId(), CheckResult.done(5, 1, 4));
        if (scripted instanceof RuntimeException failure) {
            throw failure;
        }
        return (CheckResult) scripted;
    }

    List<Integer> checkedIds() {
        return events.stream().filter(event -> event.startsWith("check "))
                .map(event -> Integer.valueOf(event.substring("check ".length()))).toList();
    }

    static Business business(int id) {
        Business business = new Business("Business " + id, "place-" + id, "chat-" + id);
        ReflectionTestUtils.setField(business, "id", id);
        return business;
    }
}
