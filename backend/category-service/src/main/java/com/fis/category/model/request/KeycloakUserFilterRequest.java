package com.fis.category.model.request;

import lombok.Data;

@Data
public class KeycloakUserFilterRequest {

    private String keyword;
    private String username;
    private String email;
}