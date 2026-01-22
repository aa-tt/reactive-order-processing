package com.reactive.order.repository;

import com.reactive.order.model.Order;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

/**
 * Order Repository using R2DBC for reactive database access
 * All queries leverage PostgreSQL B-Tree indexes for O(log n) performance
 */
@Repository
public interface OrderRepository extends R2dbcRepository<Order, Long> {
    
    /**
     * Find orders by customer ID
     * Uses: idx_orders_customer_id B-Tree index
     * Performance: O(log n + k) where k = orders per customer
     * 
     * B-Tree lookup:
     * 1. Root node → compare customer_id with keys
     * 2. Internal nodes → binary search to find range
     * 3. Leaf node → sequential scan for matching rows
     * 
     * Example: For 1M rows, ~3 page reads (log₁₀₀₀ 1,000,000)
     */
    Flux<Order> findByCustomerId(Long customerId);
    
    /**
     * Find orders by status
     * Uses: idx_orders_status B-Tree index
     * Performance: O(log n + k) where k = orders with status
     * 
     * Note: If status has low cardinality (few distinct values),
     * partial index or table scan might be more efficient
     */
    Flux<Order> findByStatus(String status);
    
    /**
     * Find single order by ID (Primary Key)
     * Uses: Primary Key B-Tree index (automatic)
     * Performance: O(log n) - single row lookup
     * 
     * Most efficient query type in B-Tree
     */
    Mono<Order> findById(Long orderId);
    
    /**
     * Get recent orders for a customer
     * Uses: idx_orders_customer_created composite B-Tree index
     * Performance: O(log n + limit)
     * 
     * Composite index structure:
     * Keys: (customer_id, created_at DESC)
     * 
     * Benefits:
     * - No sorting required (index already sorted)
     * - Index-only scan possible if selecting only indexed columns
     * - Efficient pagination with LIMIT
     * 
     * Query plan: Index Scan Backward using idx_orders_customer_created
     */
    @Query("SELECT * FROM orders " +
           "WHERE customer_id = :customerId " +
           "ORDER BY created_at DESC " +
           "LIMIT :limit")
    Flux<Order> findRecentOrdersByCustomer(Long customerId, int limit);
    
    /**
     * Count orders by customer
     * Uses: idx_orders_customer_id
     * Performance: O(log n + k) with counting optimization
     * 
     * PostgreSQL can use index-only scan if possible
     */
    @Query("SELECT COUNT(*) FROM orders WHERE customer_id = :customerId")
    Mono<Long> countByCustomerId(Long customerId);
    
    /**
     * Find orders in date range
     * Uses: idx_orders_created_at B-Tree index
     * Performance: O(log n + k) where k = rows in range
     * 
     * B+ Tree range scan:
     * 1. Navigate to start key (created_at >= startDate)
     * 2. Sequential scan through leaf nodes (linked list)
     * 3. Stop at end key (created_at < endDate)
     * 
     * Efficient for time-series queries
     */
    @Query("SELECT * FROM orders " +
           "WHERE created_at >= :startDate " +
           "AND created_at < :endDate " +
           "ORDER BY created_at")
    Flux<Order> findOrdersInDateRange(
        LocalDateTime startDate, 
        LocalDateTime endDate
    );
    
    /**
     * Find active orders by customer
     * Uses: idx_active_orders (partial index)
     * Performance: O(log n' + k) where n' = active orders count
     * 
     * Partial index only indexes rows where:
     * status IN ('PENDING', 'CONFIRMED')
     * 
     * Benefits:
     * - Smaller index size (faster lookups)
     * - Less maintenance overhead
     * - Ideal for queries with WHERE clause matching index condition
     */
    @Query("SELECT * FROM orders " +
           "WHERE status IN ('PENDING', 'CONFIRMED') " +
           "AND customer_id = :customerId")
    Flux<Order> findActiveOrdersByCustomer(Long customerId);
    
    /**
     * Find orders with amount greater than threshold
     * Uses: Sequential scan (no index on total_amount)
     * Performance: O(n) - full table scan
     * 
     * Consider adding index if this query is frequent:
     * CREATE INDEX idx_orders_total_amount ON orders(total_amount);
     */
    Flux<Order> findByTotalAmountGreaterThan(Double amount);
    
    /**
     * Complex query using multiple indexes
     * Uses: idx_orders_customer_created + idx_orders_status
     * Performance: O(log n + k)
     * 
     * Query planner may use:
     * - Bitmap Index Scan (combine multiple indexes)
     * - Index Scan + Filter
     * 
     * Run EXPLAIN ANALYZE to verify execution plan
     */
    @Query("SELECT * FROM orders " +
           "WHERE customer_id = :customerId " +
           "AND status = :status " +
           "AND created_at >= :startDate " +
           "ORDER BY created_at DESC " +
           "LIMIT :limit")
    Flux<Order> findOrdersByCustomerAndStatus(
        Long customerId,
        String status,
        LocalDateTime startDate,
        int limit
    );
    
    /**
     * Aggregate query using index
     * Uses: idx_orders_customer_created
     * Performance: O(log n + k)
     * 
     * PostgreSQL may use index-only scan for aggregations
     */
    @Query("SELECT customer_id, COUNT(*) as order_count, SUM(total_amount) as total_spent " +
           "FROM orders " +
           "WHERE created_at >= :startDate " +
           "GROUP BY customer_id " +
           "HAVING COUNT(*) > :minOrders")
    Flux<CustomerOrderStats> getCustomerOrderStatistics(
        LocalDateTime startDate,
        int minOrders
    );
    
    /**
     * Pagination with offset (less efficient for large offsets)
     * Uses: idx_orders_created_at
     * Performance: O(log n + offset + limit)
     * 
     * Problem: Must scan 'offset' rows before returning results
     * Better: Use cursor-based pagination (keyset pagination)
     */
    @Query("SELECT * FROM orders " +
           "ORDER BY created_at DESC " +
           "LIMIT :limit OFFSET :offset")
    Flux<Order> findOrdersWithOffset(int limit, int offset);
    
    /**
     * Cursor-based pagination (efficient for large datasets)
     * Uses: idx_orders_created_at
     * Performance: O(log n + limit) - constant time regardless of page
     * 
     * Keyset pagination:
     * - First page: WHERE true
     * - Next page: WHERE created_at < last_created_at
     * - No OFFSET needed!
     */
    @Query("SELECT * FROM orders " +
           "WHERE created_at < :cursor " +
           "ORDER BY created_at DESC " +
           "LIMIT :limit")
    Flux<Order> findOrdersAfterCursor(LocalDateTime cursor, int limit);
    
    /**
     * Find min/max using index
     * Uses: idx_orders_created_at
     * Performance: O(log n) - only needs first/last leaf node
     * 
     * B+ Tree optimization: Min = leftmost leaf, Max = rightmost leaf
     */
    @Query("SELECT MAX(created_at) FROM orders WHERE customer_id = :customerId")
    Mono<LocalDateTime> findLastOrderDate(Long customerId);
    
    /**
     * EXISTS query using index
     * Uses: idx_orders_customer_id
     * Performance: O(log n) - stops after finding first match
     * 
     * More efficient than COUNT(*) > 0
     */
    @Query("SELECT EXISTS(SELECT 1 FROM orders WHERE customer_id = :customerId)")
    Mono<Boolean> existsByCustomerId(Long customerId);
    
    /**
     * Update with indexed WHERE clause
     * Uses: idx_orders_status for finding rows
     * Performance: O(log n + k + k*log n) where k = matching rows
     * 
     * Steps:
     * 1. Index scan to find rows: O(log n + k)
     * 2. Update each row: O(k)
     * 3. Update index entries: O(k * log n)
     */
    @Query("UPDATE orders SET status = :newStatus " +
           "WHERE status = :oldStatus " +
           "AND customer_id = :customerId")
    Mono<Integer> updateOrderStatus(
        Long customerId,
        String oldStatus,
        String newStatus
    );
}

/**
 * DTO for aggregate query results
 */
interface CustomerOrderStats {
    Long getCustomerId();
    Long getOrderCount();
    Double getTotalSpent();
}
