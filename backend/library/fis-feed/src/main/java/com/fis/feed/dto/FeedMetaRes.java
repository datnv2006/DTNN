package com.fis.feed.dto;

import java.util.List;
import java.util.Map;

/** Lan can của feed cho FE (GET /feed-config/meta): FE KHÔNG tự cứng các giá trị này. */
public record FeedMetaRes(List<String> allowedTables, List<String> allowedConnections, String topicPrefix,
                          List<String> reservedNames, List<String> keyStyles,
                          Map<String, List<String>> reservedNamesByStyle) {
}
