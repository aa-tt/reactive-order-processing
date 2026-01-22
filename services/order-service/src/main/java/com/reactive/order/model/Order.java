package com.reactive.order.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Order entity mapped to 'orders' table with B-Tree indexed columns
 * 
 * Indexes (PostgreSQL B-Tree):
 * 1. PRIMARY KEY (id) - automatic B-Tree index
 * 2. idx_orders_customer_id - single column index
 * 3. idx_orders_status - single column index  
 * 4. idx_orders_created_at - single column index
 * 5. idx_orders_customer_created - composite (customer_id, created_at DESC)
 * 6. idx_active_orders - partial index WHERE status IN ('PENDING', 'CONFIRMED')
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table("orders")
public class Order {
    
    /**
     * Primary key with automatic B-Tree index
     * Index structure: UNIQUE B-Tree on (id)
     * Lookup: O(log n) for exact match
     */
    @Id
    private Long id;
    
    /**
     * Customer ID with dedicated B-Tree index
     * Index: idx_orders_customer_id
     * Use case: Find all orders for a customer
     * Performance: O(log n + k) where k = customer's order count
     */
    @Column("customer_id")
    private Long customerId;
    
    /**
     * Order status with B-Tree index
     * Index: idx_orders_status
     * Also part of: idx_active_orders (partial index)
     * 
     * Note: Low cardinality (few distinct values)
     * Consider partial index for specific statuses
     */
    @Column("status")
    private OrderStatus status;
    
    /**
     * Total amount (not indexed by default)
     * Consider adding index if queries filter by amount:
     * CREATE INDEX idx_orders_amount ON orders(total_amount);
     */
    @Column("total_amount")
    private BigDecimal totalAmount;
    
    /**
     * Created timestamp with B-Tree index
     * Index: idx_orders_created_at
     * Also part of: idx_orders_customer_created composite index
     * 
     * Use cases:
     * - Date range queries: WHERE created_at BETWEEN ? AND ?
     * - Time-series analytics: GROUP BY DATE(created_at)
     * - Recent orders: ORDER BY created_at DESC LIMIT N
     * 
     * Performance:
     * - Range scan: O(log n + k) via B+ Tree leaf traversal
     * - Min/Max: O(log n) - access first/last leaf node
     */
    @Column("created_at")
    private LocalDateTime createdAt;
    
    /**
     * Updated timestamp (not indexed)
     * Usually not queried frequently enough to justify index
     */
    @Column("updated_at")
    private LocalDateTime updatedAt;
    
    /**
     * JSONB metadata (not indexed by default)
     * For JSON queries, consider GIN index:
     * CREATE INDEX idx_orders_metadata ON orders USING GIN (metadata);
     */
    @Column("metadata")
    private String metadata;
    
    /**
     * Order status enum
     */
    public enum OrderStatus {
        PENDING,      // Included in idx_active_orders partial index
        CONFIRMED,    // Included in idx_active_orders partial index
        PROCESSING,
        SHIPPED,
        DELIVERED,
        CANCELLED,
        REFUNDED
    }
}
