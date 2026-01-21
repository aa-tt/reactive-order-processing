# Kubernetes Manifests - Tasks Mapping

This document maps each task to corresponding Kubernetes manifests and components.

## Task 1: Reactive Microservices Architecture

### Task 1.1: Build Event-Driven Order Processing System
**Objective**: Design a reactive order processing system using Spring WebFlux with backpressure handling

**Manifest File**: `01-order-service.yaml`

**Components**:
- **Deployment**: 3-replica Order Service with Spring WebFlux
- **ConfigMap**: Application configuration with R2DBC settings
- **Service**: ClusterIP for internal communication
- **ServiceAccount**: RBAC for service
- **PodDisruptionBudget**: Ensure minimum availability (1 replica)
- **Storage**: Ephemeral state management

**Configuration**:
```yaml
- WebFlux base path: /api/v1
- R2DBC URL: r2dbc:postgresql://postgres-service:5432/orders_db
- Kafka bootstrap: kafka-service:9092
- Connection pool: 10-20 connections
- Health checks: Liveness (30s) + Readiness (15s)
```

**Data Structures Implemented**:
- Trie: Product search via dedicated service (see Task 7.1)
- Bloom Filter: Order ID validation before expensive queries
- Skip List: Order queue management in Stream Processor
- Concurrent HashMap: Lock-striped order state management

**Design Patterns**:
- Circuit Breaker: Integrated via Resilience4j
- Saga Pattern: Implemented in Task 6.1
- Publisher-Subscriber: Kafka topics for events
- Command Pattern: REST endpoints for operations

### Task 1.2: Implement Reactive API Gateway with Rate Limiting
**Objective**: Build an API Gateway using Spring Cloud Gateway with distributed rate limiting

**Manifest File**: `02-api-gateway.yaml`

**Components**:
- **Deployment**: 2-replica API Gateway with Spring Cloud Gateway
- **ConfigMap**: Route configuration and rate limiting rules
- **Service**: LoadBalancer for external traffic
- **ServiceAccount**: RBAC for service

**Configuration**:
```yaml
- Routes: /api/v1/orders/** → order-service:8080
- Rate limiting: Token Bucket with Redis backend
- Per-user limit: 1000 req/min
- Burst capacity: 200 requests
- Circuit breaker: 50% failure rate threshold
```

**Data Structures Implemented**:
- Token Bucket (Leaky Bucket): Redis-backed rate limiting
- LRU Cache: JWT token caching with LinkedHashMap
- Priority Queue: Request prioritization by user tier
- Ring Buffer: API request logging with bounded memory

**Design Patterns**:
- Gateway Pattern: Single entry point
- Adapter Pattern: API transformation
- Chain of Responsibility: Sequential filters
- Decorator Pattern: Cross-cutting concerns (metrics, tracing)

---

## Task 2: Event-Driven Architecture & Stream Processing

### Task 2.1: Build Real-Time Analytics Pipeline with Kafka Streams
**Objective**: Process millions of events per second for real-time user behavior analytics

**Manifest File**: `04-stream-processing.yaml`

**Components**:
- **Deployment**: 2-replica Stream Processor with Kafka Streams
- **ConfigMap**: Stream processing topology configuration
- **Service**: ClusterIP for internal metrics exposure
- **StatefulSet**: Kafka & Zookeeper infrastructure (03-kafka-infrastructure.yaml)

**Configuration**:
```yaml
- Application ID: stream-processor-app
- Replication factor: 3
- Exactly-once semantics enabled
- State store: RocksDB
- Num stream threads: 4
- Cache buffer: 100MB
```

**Data Structures Implemented**:
- Count-Min Sketch: Top-K product tracking
- HyperLogLog: Unique user count estimation
- Time-Series Database: Ordered metrics storage
- Segment Tree: Range query optimization

**Design Patterns**:
- Event Sourcing: Kafka as event store
- CQRS: Separate read/write models
- Materialized View: Pre-computed aggregations
- Streaming Aggregation: Windowed computations (tumbling, hopping, sliding)

**Topics Created**:
```
- order-events (3 partitions, RF=3)
- order-created, order-confirmed, order-shipped
- payment-events, inventory-events
```

### Task 2.2: Implement Change Data Capture (CDC) Pipeline
**Objective**: Stream database changes to Elasticsearch for real-time search indexing

**Manifest Files**: 
- `03-kafka-infrastructure.yaml` (Kafka Connect)
- `04-stream-processing.yaml` (Kafka Connect deployment)
- `12-performance-optimization.yaml` (Elasticsearch sink)

**Components**:
- **Kafka Connect**: Distributed connector framework (2 replicas)
- **PostgreSQL**: Replication slot configuration for CDC
- **Elasticsearch**: CDC sink for full-text search

**Configuration**:
```yaml
# PostgreSQL
- wal_level: logical
- max_replication_slots: 10
- max_wal_senders: 10

# Kafka Connect
- storage_replication_factor: 3
- config_storage_topic: __connect_config
- offset_storage_topic: __connect_offset
- status_storage_topic: __connect_status
```

**Data Structures Implemented**:
- Write-Ahead Log: Debezium captures pre-apply changes
- Merkle Tree: Verify consistency between DB and Elasticsearch
- Immutable Log: Kafka topics as distributed append-only log
- Inverted Index: Elasticsearch full-text search structure

**Design Patterns**:
- Transactional Outbox: Atomicity between DB and Kafka
- Change Data Capture: Database change streaming
- Idempotent Consumer: Handle duplicate events
- Schema Registry: Avro/Protobuf schema evolution

---

## Task 3: Distributed Data Systems & Caching

### Task 3.1: Design Multi-Level Caching Strategy
**Objective**: Implement L1 (local), L2 (Redis), L3 (CDN) caching with cache invalidation

**Manifest File**: `05-data-infrastructure.yaml`

**Components**:
- **Redis StatefulSet**: 3-node cluster with persistent storage
- **ConfigMap**: Redis cluster configuration
- **Service**: ClusterIP for internal access

**Configuration**:
```yaml
# Redis Cluster
- Replicas: 3
- Storage: 5Gi per node
- Maxmemory: 512MB per instance
- Eviction policy: allkeys-lru
- Persistence: AOF enabled
- Replication: Cross-node
```

**Data Structures Implemented**:
- LRU Cache: Local memory with LinkedHashMap
- Consistent Hashing: Distribute across Redis cluster
- Probabilistic Cache: Bloom Filter + Cache coordination
- Lock-free structures: Redis Lua scripts for atomic operations

**Design Patterns**:
- Cache-Aside: Application manages population
- Write-Through: Simultaneous cache/DB writes
- Write-Behind: Async DB updates
- Cache Stampede Prevention: Lock-based early expiration

### Task 3.2: Build Distributed Lock Service
**Objective**: Implement distributed locking for critical sections across microservices

**Manifest Files**: 
- `05-data-infrastructure.yaml` (Redis for Redlock)
- `11-security.yaml` (Vault for coordination)

**Components**:
- **Redis Cluster**: Redlock algorithm implementation
- **Vault**: ZooKeeper-like coordination
- **SPIRE**: Leader election (via 11-security.yaml)

**Configuration**:
```yaml
# Redlock
- Min masters: 2 (for 3-node cluster)
- Key expiration: 30 seconds
- Retry count: 3
- Retry delay: 100ms

# Vault
- Leader election: Enabled
- Fencing tokens: Monotonic increments
```

**Data Structures Implemented**:
- Lock-Free Queue: Michael-Scott algorithm
- Distributed Hash Table: Redis cluster slots
- Vector Clocks: Causality tracking
- Gossip Protocol: Member detection

**Design Patterns**:
- Distributed Lock: Redlock algorithm
- Leader Election: Vault integration
- Fencing Token: Split-brain prevention
- Two-Phase Commit: Atomic distributed transactions

---

## Task 4: Big Data & Stream Processing

### Task 4.1: Build Batch + Streaming Lambda Architecture
**Objective**: Process historical data with Spark and real-time data with Kafka Streams

**Manifest File**: `06-batch-processing.yaml`

**Components**:
- **Batch Processor Deployment**: Spring Batch integration
- **Spark Config**: PySpark job configuration
- **ConfigMap**: Batch job scheduling

**Configuration**:
```yaml
# Spark
- Master: K8s cluster mode
- Executor instances: 3
- Executor cores: 2
- Executor memory: 1Gi
- SQL shuffle partitions: 12
- Adaptive query execution: Enabled

# Batch Jobs
- orderProcessingJob: Transform raw orders
- analyticsAggregationJob: Aggregate metrics
```

**Data Structures Implemented**:
- Partitioned Hash Table: Data distribution across Spark
- Watermark Buffer: Handle late-arriving events
- Columnar Storage (Parquet): Efficient compression
- B+ Tree: Index for range queries

**Design Patterns**:
- Lambda Architecture: Separate batch/speed layers
- Kappa Architecture: Unified streaming fallback
- Watermark: Event-time vs processing-time handling
- Micro-Batching: Combine efficiency with throughput

### Task 4.2: Implement Distributed Job Scheduler
**Objective**: Build a fault-tolerant job scheduler for ETL pipelines

**Manifest File**: `06-batch-processing.yaml`

**Components**:
- **CronJob**: Daily aggregation (2 AM)
- **CronJob**: Hourly metrics sync (every hour)
- **CronJob**: Weekly cleanup (Sunday 3 AM)

**Configuration**:
```yaml
# Daily Aggregation
- Schedule: "0 2 * * *"
- Timeout: Job-specific
- Restart policy: OnFailure

# Hourly Metrics
- Schedule: "0 * * * *"
- Parallel jobs: 1
- Concurrency policy: Forbid

# Weekly Cleanup
- Schedule: "0 3 * * 0"
- History limit: 3 jobs
```

**Data Structures Implemented**:
- Directed Acyclic Graph: Task dependency modeling
- Topological Sort: Execution order determination
- Priority Queue: Task prioritization
- Distributed Queue: Celery/RabbitMQ integration

**Design Patterns**:
- Workflow: Multi-step process orchestration
- Compensating Transaction: Failure rollback
- Retry with Exponential Backoff: Transient failure handling
- Dead Letter Queue: Permanent failure handling

---

## Task 5: Cloud-Native & Kubernetes

### Task 5.1: Implement Service Mesh with Istio
**Objective**: Add observability, security, and traffic management to microservices

**Manifest Files**:
- `08-service-mesh.yaml` (Istio policies + Jaeger)
- `11-security.yaml` (mTLS with SPIRE)

**Components**:
- **VirtualService**: Traffic management
- **DestinationRule**: Load balancing policies
- **RequestAuthentication**: JWT validation
- **AuthorizationPolicy**: Service-to-service authorization
- **PeerAuthentication**: mTLS enforcement
- **Jaeger**: Distributed tracing

**Configuration**:
```yaml
# VirtualService
- Routes: order-service with 90/10 traffic split (canary)
- Timeout: 30 seconds
- Retries: 3 attempts, 10s per try

# DestinationRule
- Load balancer: LEAST_REQUEST
- Connection pool: 100 TCP, 100 HTTP pending
- Outlier detection: 5 consecutive errors

# PeerAuthentication
- Mode: STRICT (mTLS required)
- Namespace: reactive-order-system

# Jaeger
- Sampling: 100%
- Trace ID: For request correlation
```

**Data Structures Implemented**:
- Service Registry: Hash Map for service tracking
- Circuit Breaker State Machine: Open/Half-Open/Closed
- Request Routing Tree: Header/path/weight-based routing
- Distributed Trace Graph: Span DAG representation

**Design Patterns**:
- Service Mesh: Network concerns decoupling
- Sidecar: Envoy proxy per container
- Bulkhead: Resource isolation
- Retry: Automatic failure recovery
- Canary Deployment: Gradual traffic shift

### Task 5.2: Build Auto-Scaling System with Custom Metrics
**Objective**: Implement HPA/VPA with application-specific metrics from Prometheus

**Manifest File**: `09-scaling-policies.yaml`

**Components**:
- **HorizontalPodAutoscaler**: CPU/Memory/Custom metrics
- **VerticalPodAutoscaler**: Right-sizing recommendations
- **NetworkPolicy**: Traffic isolation

**Configuration**:
```yaml
# Order Service HPA
- Min replicas: 2, Max: 10
- CPU target: 70% utilization
- Memory target: 80% utilization
- Custom metric: http_request_duration_seconds < 100ms
- Scale up: 100% increase per 30s
- Scale down: 50% decrease per 60s

# Stream Processor HPA
- Min replicas: 1, Max: 5
- CPU target: 75%
- Memory target: 85%

# API Gateway HPA
- Min replicas: 1, Max: 8
- CPU target: 65%
- Memory target: 75%

# VPA (Vertical)
- Mode: Auto (recommend + apply)
- Min/Max resources: Bounded
- Controlled values: Requests only
```

**Data Structures Implemented**:
- Time-Series Database: Metric storage with timestamps
- Moving Average: Smooth metric fluctuations
- Exponential Weighted Moving Average: Recency bias
- Histogram: Latency distribution (P50, P95, P99)

**Design Patterns**:
- Observer: Metrics collection trigger
- Strategy: Different scaling algorithms
- Throttling: Prevent flapping
- Health Check: Liveness/readiness probes

---

## Task 6: Distributed Transactions & Consistency

### Task 6.1: Implement Saga Pattern for Distributed Transactions
**Objective**: Coordinate multi-service transactions without 2PC

**Manifest File**: `10-distributed-transactions.yaml`

**Components**:
- **Saga Coordinator**: Orchestrates transactions
- **Payment Service**: Handles payment saga step
- **Inventory Service**: Manages stock saga step
- **Shipping Service**: Coordinates delivery saga step
- **Order Service**: Initiates saga (01-order-service.yaml)

**Configuration**:
```yaml
# Saga Coordinator
- Service URLs: order, payment, inventory, shipping
- Timeout: 300 seconds
- Compensation enabled: true
- Event correlation: Correlation ID tracking

# Payment Service
- Port: 8081
- Replicas: 2
- Kafka topics: payment-events

# Inventory Service
- Port: 8082
- Replicas: 2
- Kafka topics: inventory-events

# Shipping Service
- Port: 8083
- Replicas: 2
- Kafka topics: shipping-events
```

**Data Structures Implemented**:
- State Machine: Saga execution state tracking
- Event Log: Append-only transaction history
- Correlation ID Map: Distributed transaction tracking
- Pending Operations Queue: Compensating actions

**Design Patterns**:
- Saga: Multi-service transaction coordination
- Compensating Transaction: Failure rollback
- Orchestrator: Central coordinator model
- Event Choreography: Event-driven autonomy

**Saga Steps**:
1. CreateOrder → OrderCreated
2. ReserveInventory → InventoryReserved
3. ProcessPayment → PaymentProcessed
4. CreateShipment → ShipmentCreated
5. Compensation: Reverse in opposite order

### Task 6.2: Build Eventually Consistent System with Conflict Resolution
**Objective**: Handle concurrent updates in distributed database

**Manifest Files**:
- `05-data-infrastructure.yaml` (PostgreSQL replication)
- `03-kafka-infrastructure.yaml` (Event log)

**Configuration**:
```yaml
# PostgreSQL Multi-Master
- Replication slots: Enabled (10 max)
- WAL level: logical
- Replication: Asynchronous

# Conflict Resolution
- Algorithm: Last-Write-Wins with vector clocks
- Timestamp: Lamport clock implementation
- CRDT: G-Counter for append-only aggregates

# Eventual Consistency
- Quorum: 2 writes required, 1 read
- Read repair: During query execution
- Anti-entropy: Background synchronization (weekly)
```

**Data Structures Implemented**:
- Vector Clocks: Causality tracking
- Lamport Timestamps: Total event ordering
- CRDT: Conflict-free replication (G-Counter, PN-Counter, LWW-Register)
- Merkle Tree: Replica consistency verification

**Design Patterns**:
- Eventually Consistent: Temporary inconsistency acceptance
- Quorum: Strong consistency fallback
- Read Repair: Consistency during reads
- Anti-Entropy: Background consistency restoration

---

## Task 7: GraphQL & API Design

**Note**: GraphQL implementation is in application code, but infrastructure supports it:

**Related Components**:
- Stream Processor (04-stream-processing.yaml): Materialized views for resolver efficiency
- Elasticsearch (12-performance-optimization.yaml): Full-text search for GraphQL filters
- Redis (05-data-infrastructure.yaml): DataLoader batch operation caching

**Configuration**:
```yaml
# DataLoader batching
- Batch window: Single tick (event loop)
- Batch size: 1000 items
- Cache: Per-request context

# Pagination
- Cursor format: Base64-encoded offset
- Page size: 50 items (configurable)
- Forward/backward: Bidirectional support

# Authorization
- Field-level: Via @Authorized annotation
- Role-based: RBAC integration
- User context: JWT claim extraction
```

---

## Task 8: Observability & Monitoring

### Task 8.1: Implement Distributed Tracing System
**Objective**: Track requests across 20+ microservices with context propagation

**Manifest File**: `07-monitoring.yaml` + `08-service-mesh.yaml`

**Components**:
- **Jaeger**: All-in-one tracing backend
- **Prometheus**: Metrics collection
- **OpenTelemetry**: Instrumentation library

**Configuration**:
```yaml
# Jaeger
- Sampling: 100% (adjustable)
- Storage: In-memory (production: Cassandra/Elasticsearch)
- Ports: 6831 (UDP), 5778 (serve), 16686 (UI)

# Trace Context Propagation
- HTTP: W3C Trace Context header
- Kafka: Message headers
- gRPC: Metadata

# Span Correlation
- Trace ID: Unique per request
- Span ID: Unique per operation
- Parent span ID: Call chain tracking
```

**Data Structures Implemented**:
- Directed Acyclic Graph: Trace span relationships
- Span Context: Trace ID + Span ID + Baggage
- Sampling Reservoir: Probabilistic sampling
- Time-Series Index: Trace query optimization

**Design Patterns**:
- Correlation ID: Request tracking across services
- Distributed Tracing: End-to-end latency observation
- Context Propagation: Metadata flow through chain
- Span Decorator: Custom attribute injection

### Task 8.2: Build Anomaly Detection System
**Objective**: Detect unusual patterns in metrics using statistical methods

**Manifest File**: `07-monitoring.yaml`

**Components**:
- **Prometheus**: Metric collection and alerting
- **Grafana**: Visualization and dashboard
- **AlertManager**: Alert routing and notification

**Configuration**:
```yaml
# Prometheus Alert Rules
- Order Service high latency: P95 > 1s for 5 min
- High error rate: > 5% for 5 min
- Kafka consumer lag: > 10k for 10 min
- PostgreSQL disk: > 80% for 5 min
- Redis memory: > 90% for 5 min

# Anomaly Detection
- Algorithm: Z-score, IQR, Isolation Forest
- Window: 5-minute sliding window
- Threshold: 3 standard deviations

# Actions
- Alert severity: Critical, Warning, Info
- Notification: Slack, Email, PagerDuty
- Self-healing: Kubernetes controller (optional)
```

**Data Structures Implemented**:
- Circular Buffer: Recent metric values
- Sliding Window: Moving statistics
- Decision Tree: ML-based classification
- K-D Tree: Outlier detection via nearest neighbors

**Design Patterns**:
- Observer: Metric collection trigger
- Strategy: Pluggable detection algorithms
- Self-Healing: Auto-remediation via controllers
- Threshold-Based: Rule-driven alerting

---

## Task 9: Security & Authentication

### Task 9.1: Implement Zero-Trust Security Architecture
**Objective**: Secure inter-service communication with mTLS and policy enforcement

**Manifest File**: `11-security.yaml`

**Components**:
- **SPIRE Server**: Central identity control plane
- **SPIRE Agents**: DaemonSet on each node
- **OPA**: Policy-based authorization
- **Vault**: Secret and certificate management

**Configuration**:
```yaml
# SPIRE
- Trust domain: example.com
- Node attestation: Kubernetes ServiceAccount
- Workload attestation: Pod labels
- SVID TTL: 60 minutes
- Bundle refresh: 60 seconds

# OPA
- Policy engine: Rego language
- Port: 8181
- Policies: /policies/policy.rego
- Decision: /v1/data/kubernetes/authz

# Vault
- Storage: PostgreSQL backend
- Seal: Shamir (production: HSM)
- Rotation policy: 90 days
- Audit logging: Enabled

# mTLS (PeerAuthentication)
- Mode: STRICT
- Certificate issuer: SPIRE
- Mutual authentication: Required
```

**Data Structures Implemented**:
- Certificate Chain: Trust hierarchy
- Public Key Infrastructure: Asymmetric cryptography
- JWT Payload: Claims-based authentication
- Policy Decision Tree: Authorization rule evaluation

**Design Patterns**:
- Zero Trust: Never trust, always verify
- Certificate Rotation: Automated renewal
- Token Introspection: Distributed auth service
- Policy-Based Authorization: OPA integration

### Task 9.2: Build Rate Limiting & DDoS Protection
**Objective**: Protect APIs from abuse with multi-layer rate limiting

**Manifest File**: `02-api-gateway.yaml` + `11-security.yaml`

**Configuration**:
```yaml
# API Gateway Rate Limiting
- Algorithm: Token Bucket
- Global rate: 10000 req/min
- Per-user rate: 1000 req/min
- Premium user rate: 5000 req/min
- Burst capacity: 200 requests

# Sliding Window Log
- Window size: 60 seconds
- Data structure: Sorted Set (Redis)
- Precision: Request timestamp

# Geographic Rate Limiting
- Default rate: 100 req/min
- High-risk countries: 10 req/min (KP, IR, etc.)
- Algorithm: Trie for IP prefix matching

# DDoS Protection
- Blacklist: Bloom Filter
- Whitelist: Hash table
- CAPTCHA: For suspicious traffic
- Request validation: Checksum verification
```

**Data Structures Implemented**:
- Token Bucket: Rate limiting algorithm
- Sliding Window Log: Precise rate calculation
- Trie: IP prefix matching
- Bloom Filter: Quick blocklist lookup

**Design Patterns**:
- Token Bucket: Burst allowance
- Sliding Window: Time-based rate calculation
- Throttling: Request rate limiting
- Blacklist/Whitelist: Entity-based filtering

---

## Task 10: Performance Optimization

### Task 10.1: Optimize Database Query Performance
**Objective**: Reduce query latency from 500ms to <50ms for critical APIs

**Manifest File**: `12-performance-optimization.yaml`

**Components**:
- **PostgreSQL**: Indexes and query optimization
- **Connection Pooling**: HikariCP configuration
- **Read Replicas**: Replication setup

**Configuration**:
```yaml
# PostgreSQL Optimization
- Composite indexes: (customer_id, created_at)
- Partial indexes: WHERE status IN ('PENDING', 'CONFIRMED')
- BRIN indexes: For time-series data
- Materialized views: Pre-computed aggregations

# Connection Pooling (HikariCP)
- Initial pool size: 10
- Maximum pool size: 20
- Validation query: SELECT 1
- Leak detection: 60 seconds
- Auto-commit: Disabled for transactions

# Query Analysis
- EXPLAIN ANALYZE: Slow query detection
- Statistics: ANALYZE tables regularly
- Vacuum: VACUUM ANALYZE on schedule
```

**Data Structures Implemented**:
- B-Tree / B+ Tree: Database indexes
- Hash Index: Equality query optimization
- GiST: Complex data type indexing
- Connection Pool (Queue): Resource reuse

**Design Patterns**:
- Repository: Data access abstraction
- Unit of Work: Batch DB operations
- Read-Through Cache: Transparent caching
- Database Sharding: Horizontal partitioning

### Task 10.2: Implement Backpressure in Reactive Streams
**Objective**: Prevent overwhelming downstream services with flow control

**Manifest File**: `12-performance-optimization.yaml`

**Components**:
- **Backpressure Monitor**: Reactive stream monitoring
- **Bounded Buffers**: Project Reactor configuration
- **Micrometer**: Metrics collection

**Configuration**:
```yaml
# Reactor Configuration
- Buffer size: 1024 items
- Drop strategy: DROP_LATEST
- Sampling rate: 0.1 (10%)
- Window size: 100 events

# Monitoring
- Metrics interval: 5 seconds
- Backpressure signals: Counted
- Buffer fill rate: Tracked
- Latency distribution: Histogram

# Elastic Scheduler
- Worker threads: CPU cores
- Bounded elastic queue: 100k
- Task execution: Queued
```

**Data Structures Implemented**:
- Ring Buffer (Disruptor): Lock-free bounded queue
- Bounded Buffer: Prevent unbounded memory growth
- Rate Limiter: Token bucket flow control
- Subscription Tree: Reactive graph management

**Design Patterns**:
- Backpressure: Flow control in reactive streams
- Producer-Consumer: Bounded queue orchestration
- Buffering: Smooth bursty traffic
- Sampling: Intermediate value dropping under load

---

## Deployment Order

Recommended deployment sequence:

1. **Phase 1: Namespaces & Storage**
   - `00-namespace.yaml`

2. **Phase 2: Infrastructure**
   - `03-kafka-infrastructure.yaml`
   - `05-data-infrastructure.yaml` (PostgreSQL, Redis)

3. **Phase 3: Core Services**
   - `01-order-service.yaml`
   - `02-api-gateway.yaml`
   - `04-stream-processing.yaml` (Kafka Connect)

4. **Phase 4: Additional Services**
   - `10-distributed-transactions.yaml` (Saga + Payment/Inventory/Shipping)
   - `06-batch-processing.yaml` (Batch jobs and CronJobs)

5. **Phase 5: Observability**
   - `07-monitoring.yaml` (Prometheus, Grafana)
   - `08-service-mesh.yaml` (Istio + Jaeger)

6. **Phase 6: Security & Scaling**
   - `11-security.yaml` (SPIRE, OPA, Vault)
   - `09-scaling-policies.yaml` (HPA, VPA, NetworkPolicies)

7. **Phase 7: Optimization**
   - `12-performance-optimization.yaml` (Database tuning, Elasticsearch)

---

## File Statistics

- Total Kubernetes manifests: 12 YAML files
- Total resources: 150+ Kubernetes objects
- Services: 25+
- Deployments: 12+
- StatefulSets: 5+
- ConfigMaps: 15+
- ServiceAccounts: 15+
- RBAC rules: 8+
- NetworkPolicies: 4+
- HPA/VPA: 4+
- CronJobs: 3+
- Line count: 5000+ lines

## Quick Commands

```bash
# Deploy everything
kubectl apply -f k8s/

# Deploy specific component
kubectl apply -f k8s/01-order-service.yaml

# Check deployment status
kubectl get deployments -n reactive-order-system

# Watch pods
kubectl get pods -n reactive-order-system -w

# Check services
kubectl get svc -n reactive-order-system

# View logs
kubectl logs -f deployment/order-service -n reactive-order-system

# Port forward
kubectl port-forward svc/api-gateway 8080:80 -n reactive-order-system

# Delete deployment
kubectl delete deployment order-service -n reactive-order-system
```
