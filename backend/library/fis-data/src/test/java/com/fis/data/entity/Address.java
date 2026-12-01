package com.fis.data.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * @author Phuc Vu Minh
 * @since 28/08/2025
 */
@Getter
@Setter
@Entity
@Table(name = "customer")
public class Address {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    private String city;
    
}
