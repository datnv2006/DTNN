package com.business.common.specification;

import com.business.common.entity.SystemEventNotify;
import com.business.common.model.request.NotificationFilter;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class NotificationSpecification {

    public Specification<SystemEventNotify> findAll(NotificationFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.notEqual(root.get("status"), "fail"));
            predicates.add(cb.equal(root.get("recipientId"), filter.getRecipientId()));
            predicates.add(cb.equal(root.get("recipientType"), filter.getRecipientType()));
            predicates.add(cb.equal(root.get("channelId"), filter.getChannelId()));
            if ("new".equalsIgnoreCase(filter.getFilter())) {
                predicates.add(cb.isNull(root.get("readAt")));
            }
            query.orderBy(cb.desc(root.get("sentAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}


