package com.netgrif.quartz.mongodb.util;

import com.mongodb.client.model.Filters;
import org.bson.BsonDocument;
import org.bson.conversions.Bson;
import org.quartz.impl.matchers.GroupMatcher;

import java.util.Collection;
import java.util.regex.Pattern;

public class QueryHelper {

    public Bson matchingKeysConditionFor(GroupMatcher<?> matcher) {
        final String compareToValue = matcher.getCompareToValue();

        switch (matcher.getCompareWithOperator()) {
            case EQUALS:
                return Filters.eq(Keys.KEY_GROUP, compareToValue);
            // The matcher value is a literal string (as in RAMJobStore), so regex metacharacters must be escaped.
            case STARTS_WITH:
                return Filters.regex(Keys.KEY_GROUP, "^" + Pattern.quote(compareToValue));
            case ENDS_WITH:
                return Filters.regex(Keys.KEY_GROUP, Pattern.quote(compareToValue) + "$");
            case CONTAINS:
                return Filters.regex(Keys.KEY_GROUP, Pattern.quote(compareToValue));
        }

        return new BsonDocument();
    }

    public Bson inGroups(Collection<String> groups) {
        return Filters.in(Keys.KEY_GROUP, groups);
    }
}
