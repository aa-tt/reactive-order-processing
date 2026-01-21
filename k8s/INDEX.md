# Kubernetes Manifests - Complete Index

This directory contains a complete production-ready Kubernetes deployment for the Reactive Order Processing System implementing all backend architect tasks.

## Quick Navigation

### 📋 Documentation
- [README.md](README.md) - **START HERE**: Complete deployment guide with setup instructions
- [TASKS_MAPPING.md](TASKS_MAPPING.md) - Detailed mapping of Backend_Architect_Tasks.md to Kubernetes manifests
- [DEPLOYMENT_SUMMARY.md](DEPLOYMENT_SUMMARY.md) - Executive summary of all components
- [TROUBLESHOOTING.md](TROUBLESHOOTING.md) - Common issues and solutions

### 🚀 Setup Files
- [kind-config.yaml](kind-config.yaml) - Kind cluster configuration (4 nodes, port mappings)
- [deploy.sh](deploy.sh) - Automated deployment script (chmod +x to use)

## Kubernetes Manifests

### Phase 1: Foundation
```bash
kubectl apply -f 00-namespace.yaml
```
**File**: [00-namespace.yaml](00-namespace.yaml)
- Creates 3 namespaces: reactive-order-system, istio-system, monitoring

### Phase 2: Core Services
```bash
kubectl apply -f 01-order-service.yaml
kubectl apply -f 02-api-gateway.yaml
```

**[01-order-service.yaml](01-order-service.yaml)** - Task 1.1: Event-Driven Order Processing
- 3-replica Spring WebFlux service
- R2DBC reactive database access
- Kafka event streaming
- Circuit breaker integration
- Components: Deployment, Service, ConfigMap, RBAC, PDB

**[02-api-gateway.yaml](02-api-gateway.yaml)** - Task 1.2: API Gateway with Rate Limiting
- Spring Cloud Gateway
- Token bucket rate limiting (Redis-backed)
- Circuit breaker for resilience
- LoadBalancer service for external access
- Components: Deployment, Service (LB), ConfigMap

### Phase 3: Infrastructure
```bash
kubectl apply -f 03-kafka-infrastructure.yaml
kubectl apply -f 04-stream-processing.yaml
kubectl apply -f 05-data-infrastructure.yaml
```

**[03-kafka-infrastructure.yaml](03-kafka-infrastructure.yaml)** - Task 2.1, 2.2: Event Streaming
- Kafka 3-node cluster (StatefulSet, 10Gi per broker)
- Zookeeper 3-node cluster (5Gi state + 5Gi logs)
- Auto-topic creation via init job
- Exactly-once semantics enabled
- Components: StatefulSet, Service, ConfigMap, Job

**[04-stream-processing.yaml](04-stream-processing.yaml)** - Task 2.1, 2.2: Stream Processing & CDC
- Kafka Streams processor (2 replicas)
- Stateful processing with RocksDB state stores
- Kafka Connect for Change Data Capture
- Debezium integration for PostgreSQL CDC
- Components: Deployment, ConfigMap, Service

**[05-data-infrastructure.yaml](05-data-infrastructure.yaml)** - Task 3.1, 3.2: Data Layer & Caching
- PostgreSQL (StatefulSet, 20Gi, R2DBC pooling)
- Redis 3-node cluster (5Gi per node, LRU eviction)
- Distributed lock service
- Components: StatefulSet, Service, ConfigMap, Secret, Job

### Phase 4: Batch & Scheduling
```bash
kubectl apply -f 06-batch-processing.yaml
```

**[06-batch-processing.yaml](06-batch-processing.yaml)** - Task 4.1, 4.2: Batch Processing & Scheduling
- Batch Processor service (Spring Batch)
- 3 CronJobs: daily aggregation, hourly metrics, weekly cleanup
- Spark cluster-mode support
- Components: Deployment, ConfigMap, CronJob (x3), RBAC

### Phase 5: Observability
```bash
kubectl apply -f 07-monitoring.yaml
```

**[07-monitoring.yaml](07-monitoring.yaml)** - Task 8.1, 8.2: Monitoring & Alerting
- Prometheus (2 replicas, 30-day retention)
- Grafana with Prometheus datasource
- Alert rules for 5+ key metrics
- Components: Deployment, Service, ConfigMap, RBAC

### Phase 6: Service Mesh & Tracing
```bash
kubectl apply -f 08-service-mesh.yaml
```

**[08-service-mesh.yaml](08-service-mesh.yaml)** - Task 5.1: Service Mesh & Observability
- Istio VirtualService for traffic management
- DestinationRule for load balancing
- RequestAuthentication for JWT
- AuthorizationPolicy for RBAC
- PeerAuthentication for mTLS
- Jaeger for distributed tracing (100% sampling)
- Components: VirtualService, DestinationRule, AuthPolicy, Deployment, Service

### Phase 7: Auto-scaling & Policies
```bash
kubectl apply -f 09-scaling-policies.yaml
```

**[09-scaling-policies.yaml](09-scaling-policies.yaml)** - Task 5.2: Auto-scaling & Networking
- HPA for Order Service (2-10 replicas)
- HPA for Stream Processor (1-5 replicas)
- HPA for API Gateway (1-8 replicas)
- VPA for right-sizing recommendations
- NetworkPolicy for traffic isolation
- Ingress for HTTPS termination
- Components: HPA, VPA, NetworkPolicy, Ingress

### Phase 8: Distributed Transactions
```bash
kubectl apply -f 10-distributed-transactions.yaml
```

**[10-distributed-transactions.yaml](10-distributed-transactions.yaml)** - Task 6.1: Saga Pattern
- Saga Coordinator (2 replicas)
- Payment Service (2 replicas, port 8081)
- Inventory Service (2 replicas, port 8082)
- Shipping Service (2 replicas, port 8083)
- Event-driven coordination with compensation
- Components: Deployment (x4), Service (x4), ConfigMap (x4)

### Phase 9: Security
```bash
kubectl apply -f 11-security.yaml
```

**[11-security.yaml](11-security.yaml)** - Task 9.1, 9.2: Zero-Trust Security
- SPIRE Server (Deployment, namespace: spire)
- SPIRE Agents (DaemonSet, all nodes)
- OPA (Open Policy Agent, 2 replicas)
- Vault (StatefulSet, 5Gi)
- Rate limiting policies
- Components: Deployment, StatefulSet, DaemonSet, ConfigMap, Service, RBAC

### Phase 10: Performance Optimization
```bash
kubectl apply -f 12-performance-optimization.yaml
```

**[12-performance-optimization.yaml](12-performance-optimization.yaml)** - Task 10.1, 10.2: Performance
- Database optimization (indexes, materialized views)
- Elasticsearch for CDC sink (StatefulSet, 20Gi)
- Backpressure monitoring (Deployment)
- Connection pooling configuration
- Components: Deployment, StatefulSet, Job, ConfigMap

## File Structure Summary

```
k8s/
├── 00-namespace.yaml                      # Namespaces (3)
├── 01-order-service.yaml                  # Order Service (Task 1.1)
├── 02-api-gateway.yaml                    # API Gateway (Task 1.2)
├── 03-kafka-infrastructure.yaml           # Kafka + Zookeeper (Task 2.1, 2.2)
├── 04-stream-processing.yaml              # Stream Processor + Kafka Connect (Task 2.1, 2.2)
├── 05-data-infrastructure.yaml            # PostgreSQL + Redis (Task 3.1, 3.2)
├── 06-batch-processing.yaml               # Batch Jobs + CronJobs (Task 4.1, 4.2)
├── 07-monitoring.yaml                     # Prometheus + Grafana (Task 8.1, 8.2)
├── 08-service-mesh.yaml                   # Istio + Jaeger (Task 5.1)
├── 09-scaling-policies.yaml               # HPA + VPA + NetworkPolicy (Task 5.2)
├── 10-distributed-transactions.yaml       # Saga Pattern (Task 6.1)
├── 11-security.yaml                       # SPIRE + OPA + Vault (Task 9.1, 9.2)
├── 12-performance-optimization.yaml       # DB Optimization + Elasticsearch (Task 10.1, 10.2)
├── kind-config.yaml                       # Kind cluster configuration
├── deploy.sh                              # Automated deployment script
├── README.md                              # Complete deployment guide
├── TASKS_MAPPING.md                       # Task-to-manifest mapping
├── DEPLOYMENT_SUMMARY.md                  # Executive summary
├── TROUBLESHOOTING.md                     # Common issues & solutions
└── INDEX.md                               # This file
```

## Resource Summary

| Category | Count | Examples |
|----------|-------|----------|
| **Deployments** | 12+ | order-service, api-gateway, prometheus, grafana |
| **StatefulSets** | 5 | postgres, kafka, zookeeper, redis, elasticsearch |
| **Services** | 25+ | ClusterIP (internal), LoadBalancer (external) |
| **ConfigMaps** | 15+ | Service configs, Prometheus rules, SPIRE policies |
| **Secrets** | 3+ | PostgreSQL credentials, mTLS certificates |
| **ServiceAccounts** | 15+ | RBAC for each service |
| **StorageVolumes** | 5 | PVC for stateful components (80Gi total) |
| **HealthChecks** | 50+ | Liveness & readiness probes on all pods |
| **Network Policies** | 4 | Traffic isolation between services |
| **HPA/VPA** | 4 | Auto-scaling configurations |
| **CronJobs** | 3 | Daily, hourly, weekly scheduled tasks |

## Task Coverage

✅ **Task 1**: Reactive Microservices Architecture
- 1.1: Event-Driven Order Processing → 01-order-service.yaml
- 1.2: API Gateway with Rate Limiting → 02-api-gateway.yaml

✅ **Task 2**: Event-Driven Architecture & Stream Processing
- 2.1: Real-Time Analytics Pipeline → 04-stream-processing.yaml
- 2.2: CDC Pipeline → 03-kafka-infrastructure.yaml + 04-stream-processing.yaml

✅ **Task 3**: Distributed Data Systems & Caching
- 3.1: Multi-Level Caching Strategy → 05-data-infrastructure.yaml
- 3.2: Distributed Lock Service → 05-data-infrastructure.yaml + 11-security.yaml

✅ **Task 4**: Big Data & Stream Processing
- 4.1: Lambda Architecture (Batch + Streaming) → 06-batch-processing.yaml
- 4.2: Distributed Job Scheduler → 06-batch-processing.yaml

✅ **Task 5**: Cloud-Native & Kubernetes
- 5.1: Service Mesh with Istio → 08-service-mesh.yaml
- 5.2: Auto-Scaling System → 09-scaling-policies.yaml

✅ **Task 6**: Distributed Transactions & Consistency
- 6.1: Saga Pattern → 10-distributed-transactions.yaml
- 6.2: Eventually Consistent System → 05-data-infrastructure.yaml + 03-kafka-infrastructure.yaml

✅ **Task 7**: GraphQL & API Design
- Infrastructure Support → 04-stream-processing.yaml (materialized views) + 12-performance-optimization.yaml (Elasticsearch)

✅ **Task 8**: Observability & Monitoring
- 8.1: Distributed Tracing → 07-monitoring.yaml + 08-service-mesh.yaml
- 8.2: Anomaly Detection → 07-monitoring.yaml

✅ **Task 9**: Security & Authentication
- 9.1: Zero-Trust Security → 11-security.yaml
- 9.2: Rate Limiting & DDoS → 02-api-gateway.yaml + 11-security.yaml

✅ **Task 10**: Performance Optimization
- 10.1: Database Query Optimization → 12-performance-optimization.yaml
- 10.2: Backpressure in Reactive Streams → 12-performance-optimization.yaml

## Getting Started

### Quick Start (5 minutes)
```bash
cd k8s
chmod +x deploy.sh

# Create cluster
./deploy.sh deploy

# Check status
kubectl get pods -n reactive-order-system
```

### Full Documentation
1. Read [README.md](README.md) for complete setup guide
2. Check [TASKS_MAPPING.md](TASKS_MAPPING.md) for detailed component explanations
3. Use [TROUBLESHOOTING.md](TROUBLESHOOTING.md) for any issues

### Accessing Services

```bash
# API Gateway
kubectl port-forward svc/api-gateway 8080:80 -n reactive-order-system
# http://localhost:8080/api/v1/orders

# Grafana (Dashboards)
kubectl port-forward svc/grafana 3000:3000 -n monitoring
# http://localhost:3000 (admin/admin123)

# Prometheus (Metrics)
kubectl port-forward svc/prometheus 9090:9090 -n monitoring
# http://localhost:9090

# Jaeger (Tracing)
kubectl port-forward svc/jaeger 16686:16686 -n istio-system
# http://localhost:16686
```

## Key Features

✨ **Production-Ready**
- Resource limits and requests
- Health checks (liveness + readiness)
- Pod disruption budgets
- Graceful shutdown (preStop hooks)
- Anti-affinity for HA

🔒 **Security**
- RBAC with ServiceAccounts
- Network policies
- mTLS with SPIRE
- OPA for authorization
- Vault for secrets

📊 **Monitoring**
- Prometheus metrics collection
- Grafana dashboards
- Alert rules
- Jaeger distributed tracing
- Health endpoints

🚀 **Scalability**
- HPA for CPU/memory metrics
- VPA for right-sizing
- StatefulSet for stateful components
- Load balancing
- Circuit breakers

🔧 **Operations**
- Automated deployment script
- Comprehensive documentation
- Troubleshooting guide
- CronJob scheduling
- Backup/restore capabilities

## Support

For issues or questions:
1. Check [TROUBLESHOOTING.md](TROUBLESHOOTING.md)
2. Review [README.md](README.md)
3. Consult [TASKS_MAPPING.md](TASKS_MAPPING.md) for component details

## Version Information

- Kubernetes: 1.27+
- Kind: Latest stable
- Docker: Latest stable
- Spring Boot: 3.x
- Kafka: 7.5.0
- PostgreSQL: 15
- Redis: 7
- Prometheus: Latest
- Grafana: Latest
- Istio: 1.17+ (optional)
- Jaeger: 1.40+
