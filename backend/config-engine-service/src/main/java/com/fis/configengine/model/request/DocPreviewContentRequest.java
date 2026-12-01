package com.fis.configengine.model.request;

import java.util.Map;

public record DocPreviewContentRequest(String revision, Map<String, String> contents) { }
