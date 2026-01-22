package com.reactive.order.service;

import com.reactive.order.model.Order;
import com.reactive.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

/**
 * Order Service demonstrating B-Tree index usage patterns
 * 
 * All queries are optimized to leverage PostgreSQL B-Tree indexes
 * for O(log n) lookup performance instead of O(n) table scans.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {
    
    private final OrderRepository orderRepository;
    
    /**
     * Get customer's orders using B-Tree index lookup
     * 
     * Index used: idx_orders_customer_id
     * Structure: B-Tree with customer_id as key
     * 
     * Execution plan:
     * Index Scan using idx_orders_customer_id on orders
     *   Index Cond: (customer_id = 12345)
     *   Cost: 0.42..8.44 rows=10
     * 
     * Performance:
     * - Locate customer_id in B-Tree: O(log n)
     * - Fetch matching rows: O(k) where k = customer's orders
     * - Total: O(log n + k)
     * 
     * For 1M orders, ~3-4 page reads to find starting point
     * 
     * @param customerId Customer ID
     * @return Flux of orders
     */
    public Flux<Order> getCustomerOrders(Long customerId) {
        log.debug("Fetching orders for customer {} using B-Tree index scan", customerId);
        
        // PostgreSQL query planner will automatically use idx_orders_customer_id
        // No need for query hints in most cases
        return orderRepository.findByCustomerId(customerId)
            .doOnSubscribe(s -> log.debug("Starting B-Tree index scan"))
            .doOnComplete(() -> log.debug("B-Tree index scan complete"));
    }
    
    /**
     * Get recent orders using composite B-Tree index
     * 
     * Index used: idx_orders_customer_created (customer_id, created_at DESC)
     * Structure: Composite B-Tree with two-level key
     * 
     * Key advantage: No sorting needed!
     * The index stores rows pre-sorted by (customer_id, created_at DESC)
     * 
     * Execution plan:
     * Index Scan Backward using idx_orders_customer_created on orders
     *   Index Cond: (customer_id = 12345)
     *   Limit: 10
     *   Cost: 0.42..2.15 rows=10
     * 
     * Performance:
     * - Navigate to (customer_id, ∞): O(log n)
     * - Traverse backwards through leaf nodes: O(limit)
     * - No sorting overhead: O(0)
     * - Total: O(log n + limit)
     * 
     * This is extremely efficient for pagination!
     * 
     * @param customerId Customer ID
     * @param limit Max results
     * @return Flux of recent orders
     */
    public Flux<Order> getRecentOrders(Long customerId, int limit) {
        log.debug("Fetching {} recent orders using composite B-Tree index (no sort needed)", limit);
        
        // Composite index provides pre-sorted data
        // PostgreSQL executes as Index Scan Backward
        return orderRepository.findRecentOrdersByCustomer(customerId, limit)
            .doOnSubscribe(s -> log.debug("Using composite index: (customer_id, created_at DESC)"))
            .doOnNext(order -> log.trace("Fetched order {} from index", order.getId()));
    }
    
    /**
     * Get orders in date range using B-Tree range scan
     * 
     * Index used: idx_orders_created_at
     * Structure: B-Tree with created_at as key
     * 
     * B+ Tree advantage for range queries:
     * 1. Navigate to start key: O(log n)
     * 2. Leaf nodes are linked (doubly-linked list)
     * 3. Sequential scan through leaves: O(k) where k = rows in range
     * 4. Stop at end key: O(1)
     * 
     * Execution plan:
     * Index Scan using idx_orders_created_at on orders
     *   Index Cond: (created_at >= '2026-01-01' AND created_at < '2026-02-01')
     *   Rows: 1000  Cost: 8.44..120.50
     * 
     * Performance:
     * - Locate start timestamp in B-Tree: O(log n)
     * - Sequential leaf traversal: O(k)
     * - Total: O(log n + k)
     * 
     * Much faster than full table scan O(n)!
     * 
     * @param startDate Start of date range
     * @param endDate End of date range
     * @return Flux of orders in range
     */
    public Flux<Order> getOrdersByDateRange(
        LocalDateTime startDate, 
        LocalDateTime endDate
    ) {
        log.debug("Fetching orders from {} to {} using B-Tree range scan", startDate, endDate);
        
        // B+ Tree allows efficient range traversal via leaf node links
        return orderRepository.findOrdersInDateRange(startDate, endDate)
            .doOnSubscribe(s -> log.debug("Starting B+ Tree range scan from leaf nodes"))
            .doOnComplete(() -> log.debug("Range scan complete"));
    }
    
    /**
     * Get active orders using partial B-Tree index
     * 
     * Index used: idx_active_orders
     * Structure: Partial B-Tree indexing only WHERE status IN ('PENDING', 'CONFIRMED')
     * 
     * Partial index benefits:
     * - Smaller index size (only indexes subset of rows)
     * - Faster lookups (fewer B-Tree levels)
     * - Less maintenance overhead (fewer index updates)
     * - Better cache hit rate
     * 
     * Execution plan:
     * Index Scan using idx_active_orders on orders
     *   Index Cond: (status = ANY(ARRAY['PENDING', 'CONFIRMED']))
     *   Filter: (customer_id = 12345)
     *   Cost: 0.28..4.30 rows=2
     * 
     * Performance:
     * - Partial index is much smaller than full index
     * - If 95% of orders are completed, partial index is 20x smaller!
     * - Lookup: O(log n') where n' = active orders count
     * 
     * @param customerId Customer ID
     * @return Flux of active orders
     */
    public Flux<Order> getActiveOrders(Long customerId) {
        log.debug("Fetching active orders using partial B-Tree index");
        
        // Partial index only contains PENDING and CONFIRMED orders
        // Much smaller and faster than full index
        return orderRepository.findActiveOrdersByCustomer(customerId)
            .doOnSubscribe(s -> log.debug("Using partial index on status"))
            .doOnNext(order -> log.trace("Found active order: {} with status {}", 
                                         order.getId(), order.getStatus()));
    }
    
    /**
     * Create new order (impacts B-Tree indexes)
     * 
     * Write performance with B-Tree indexes:
     * 1. Insert row into table: O(1)
     * 2. Update idx_orders_customer_id: O(log n) - B-Tree insert
     * 3. Update idx_orders_status: O(log n) - B-Tree insert
     * 4. Update idx_orders_created_at: O(log n) - B-Tree insert
     * 5. Update idx_orders_customer_created: O(log n) - B-Tree insert
     * 6. Update idx_active_orders (if status matches): O(log n) - B-Tree insert
     * 
     * Total: O(5 * log n) = O(log n)
     * 
     * Index maintenance cost:
     * - 5 indexes * ~10-20ms per index update
     * - Total overhead: ~50-100ms
     * - Trade-off: Slower writes for faster reads
     * 
     * @param order Order to create
     * @return Mono of created order
     */
    public Mono<Order> createOrder(Order order) {
        log.debug("Creating order - will update {} B-Tree indexes", 5);
        
        order.setCreatedAt(LocalDateTime.now());
        order.setUpdatedAt(LocalDateTime.now());
        
        return orderRepository.save(order)
            .doOnSuccess(saved -> log.info("Order {} created - B-Tree indexes updated", saved.getId()))
            .doOnError(e -> log.error("Failed to create order - B-Tree update failed", e));
    }
    
    /**
     * Update order status (impacts B-Tree indexes)
     * 
     * Update performance:
     * 1. Find row using idx_orders_customer_id: O(log n)
     * 2. Update row: O(1)
     * 3. Update idx_orders_status: O(log n) - remove old + insert new
     * 4. Update idx_active_orders (if status changes): O(log n)
     * 
     * Total: O(3 * log n) = O(log n)
     * 
     * Hot update optimization:
     * PostgreSQL tries to keep updated row on same page
     * If successful, no need to update all indexes!
     * 
     * @param orderId Order ID
     * @param newStatus New status
     * @return Mono of updated order
     */
    public Mono<Order> updateOrderStatus(Long orderId, Order.OrderStatus newStatus) {
        log.debug("Updating order {} status - will update status indexes", orderId);
        
        return orderRepository.findById(orderId)
            .flatMap(order -> {
                Order.OrderStatus oldStatus = order.getStatus();
                order.setStatus(newStatus);
                order.setUpdatedAt(LocalDateTime.now());
                
                return orderRepository.save(order)
                    .doOnSuccess(updated -> 
                        log.info("Order {} status changed {} -> {} (B-Tree indexes updated)", 
                                 orderId, oldStatus, newStatus));
            });
    }
    
    /**
     * Efficient pagination using cursor-based approach
     * 
     * Traditional pagination problem:
     * SELECT * FROM orders ORDER BY created_at DESC LIMIT 10 OFFSET 10000;
     * - Must scan 10,000 rows before returning results!
     * - Performance: O(log n + offset + limit)
     * - Slow for large offsets
     * 
     * Cursor-based pagination (keyset pagination):
     * SELECT * FROM orders 
     * WHERE created_at < :cursor 
     * ORDER BY created_at DESC 
     * LIMIT 10;
     * - Uses B-Tree index to jump directly to cursor
     * - Performance: O(log n + limit)
     * - Constant time regardless of page number!
     * 
     * @param cursor Last seen created_at timestamp
     * @param limit Page size
     * @return Flux of orders after cursor
     */
    public Flux<Order> getOrdersAfterCursor(LocalDateTime cursor, int limit) {
        log.debug("Fetching page of {} orders using cursor-based pagination (keyset)", limit);
        
        // B-Tree index allows jumping directly to cursor position
        // No need to scan previous pages!
        return orderRepository.findOrdersAfterCursor(cursor, limit)
            .doOnSubscribe(s -> log.debug("Using B-Tree index for O(log n) cursor lookup"))
            .doOnComplete(() -> log.debug("Cursor-based page fetched efficiently"));
    }
    
    /**
     * Check if customer has any orders (EXISTS query)
     * 
     * Index used: idx_orders_customer_id
     * 
     * Performance optimization:
     * Instead of: SELECT COUNT(*) FROM orders WHERE customer_id = ?
     * Use: SELECT EXISTS(SELECT 1 FROM orders WHERE customer_id = ?)
     * 
     * Benefit: Stops at first match!
     * COUNT(*) must scan all matching rows
     * EXISTS stops after finding first row
     * 
     * Performance:
     * - Navigate to customer_id in B-Tree: O(log n)
     * - Find first match: O(1)
     * - Total: O(log n)
     * 
     * vs COUNT(*): O(log n + k) where k = customer's orders
     * 
     * @param customerId Customer ID
     * @return Mono<Boolean> true if customer has orders
     */
    public Mono<Boolean> hasOrders(Long customerId) {
        log.debug("Checking if customer {} has orders using EXISTS (stops at first match)", customerId);
        
        // EXISTS is more efficient than COUNT(*) > 0
        // B-Tree lookup stops after finding first matching row
        return orderRepository.existsByCustomerId(customerId)
            .doOnSuccess(exists -> log.debug("Customer {} has orders: {}", customerId, exists));
    }
    
    /**
     * Get last order date using MIN/MAX optimization
     * 
     * Index used: idx_orders_customer_created (customer_id, created_at DESC)
     * 
     * B+ Tree MIN/MAX optimization:
     * - MIN value: Leftmost leaf node
     * - MAX value: Rightmost leaf node
     * - Only need to read one leaf node!
     * 
     * Execution plan:
     * Result  (cost=0.42..0.43 rows=1)
     *   InitPlan:
     *     Limit  (cost=0.42..0.43 rows=1)
     *       ->  Index Scan Backward using idx_orders_customer_created
     *           Index Cond: (customer_id = 12345)
     * 
     * Performance:
     * - Navigate to (customer_id, ∞): O(log n)
     * - Read first leaf node: O(1)
     * - Total: O(log n)
     * 
     * Much faster than scanning all customer's orders!
     * 
     * @param customerId Customer ID
     * @return Mono of last order date
     */
    public Mono<LocalDateTime> getLastOrderDate(Long customerId) {
        log.debug("Getting last order date using B-Tree MAX optimization");
        
        // Composite index allows efficient MAX lookup
        // Only needs to read rightmost leaf node
        return orderRepository.findLastOrderDate(customerId)
            .doOnSuccess(date -> log.debug("Last order date for customer {}: {}", customerId, date));
    }
}
