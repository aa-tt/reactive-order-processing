# Reactive Order Processing System - Kubernetes Deployment Guide

This directory contains all Kubernetes manifests for deploying the reactive order processing system with complete infrastructure, microservices, monitoring, and security components.

## Table of Contents

1. [Architecture Overview](#architecture-overview)
2. [Prerequisites](#prerequisites)
3. [Quick Start](#quick-start)
4. [Manifest Files](#manifest-files)
5. [Deployment Instructions](#deployment-instructions)
6. [Accessing Services](#accessing-services)
7. [Monitoring & Observability](#monitoring--observability)
8. [Troubleshooting](#troubleshooting)

## Architecture Overview

The system is organized into 12 main components:

```
┌─────────────────────────────────────────────────────────────┐
│                    API Gateway (Load Balancer)              │
│              Rate Limiting + Circuit Breaker                │
└─────────────────┬───────────────────────────────────────────┘
                  │
        ┌─────────┼──────────┬──────────┬──────────┐
        │         │          │          │          │
   Order Svc  Payment Svc  Inventory  Shipping  Stream Proc
        │         │          │          │          │
        └─────────┼──────────┴──────────┴──────────┘
                  │
        ┌─────────┴──────────┬──────────┬──────────┐
        │                    │          │          │
    PostgreSQL           Kafka        Redis    Elasticsearch
    (OLTP DB)          (Events)      (Cache)    (Search)
        │                    │          │          │
        └─────────┬──────────┴──────────┴──────────┘
                  │
        ┌─────────┴───────────────┐
        │                         │
    Prometheus               Jaeger
    (Metrics)               (Tracing)
        │                         │
        │      ┌──────────────────┤
        │      │                  │
       Grafana   Alertmanager   OpenTelemetry
    (Dashboards) (Alerts)      (Instrumentation)
```

### Technology Stack

- **API Gateway**: Spring Cloud Gateway with rate limiting
- **Microservices**: Spring Boot WebFlux (reactive)
- **Message Queue**: Apache Kafka with 3-node cluster
- **Database**: PostgreSQL with R2DBC
- **Caching**: Redis cluster
- **Search**: Elasticsearch
- **Stream Processing**: Kafka Streams
- **Service Mesh**: Istio (optional)
- **Container Orchestration**: Kubernetes on Kind
- **Monitoring**: Prometheus + Grafana
- **Tracing**: Jaeger
- **Security**: SPIRE for mTLS, OPA for authorization, Vault for secrets
- **Logging**: Elasticsearch (for CDC pipeline)

## Prerequisites

### Required Software

```bash
# Kubernetes cluster management
brew install kind
brew install kubectl

# Container runtime
brew install docker

# Optional but recommended
brew install istio  # For service mesh
brew install helm   # For package management
```

## Quick Start

### 1. Create Kubernetes Cluster

```bash
# Using the deployment script
cd k8s
chmod +x deploy.sh
./deploy.sh deploy

# OR manually with Kind
kind create cluster --name reactive-order-cluster --config k8s/kind-config.yaml
```

### 2. Verify Cluster

```bash
kubectl cluster-info
kubectl get nodes
```

### 3. Deploy All Components

```bash
# Option 1: Automated deployment
./deploy.sh deploy

# Option 2: Manual deployment (step by step)
kubectl apply -f 00-namespace.yaml
kubectl apply -f 01-order-service.yaml
kubectl apply -f 02-api-gateway.yaml
kubectl apply -f 03-kafka-infrastructure.yaml
kubectl apply -f 04-stream-processing.yaml
kubectl apply -f 05-data-infrastructure.yaml
kubectl apply -f 06-batch-processing.yaml
kubectl apply -f 07-monitoring.yaml
kubectl apply -f 08-service-mesh.yaml
kubectl apply -f 09-scaling-policies.yaml
kubectl apply -f 10-distributed-transactions.yaml
kubectl apply -f 11-security.yaml
kubectl apply -f 12-performance-optimization.yaml
```

## Manifest Files

### 00-namespace.yaml
Creates three main namespaces:
- `reactive-order-system`: Main application namespace
- `istio-system`: Service mesh components
- `monitoring`: Prometheus, Grafana, Alertmanager

### 01-order-service.yaml
**Task 1.1**: Order Service with WebFlux
- **Deployment**: 3 replicas (scaled to 1 for memory optimization)
- **Port**: 8080
- **Features**: R2DBC (reactive database), Kafka integration
- **Scaling**: HPA (2-10 replicas based on CPU/memory)
- **Health Checks**: Removed due to actuator endpoint issues

### 02-api-gateway.yaml
**Task 1.2**: API Gateway with Rate Limiting
- **Type**: Spring Cloud Gateway
- **Features**: Request rate limiting, circuit breaker (Resilience4j), JWT validation
- **Replicas**: 2 (scaled to 1 for memory optimization)
- **Port**: 8080 (exposed via LoadBalancer on port 80)
- **Configuration**: Token bucket algorithm with Redis backend, Circuit breaker with fallback routes

### 03-kafka-infrastructure.yaml
**Task 2.1 & 2.2**: Event Streaming Infrastructure
- **Kafka StatefulSet**: 3 brokers with persistent storage (10Gi each)
- **Zookeeper StatefulSet**: 3 nodes for coordination
- **Topics**: Auto-created via init job
  - order-events
  - order-created, order-confirmed, order-shipped
  - payment-events, inventory-events
- **Configuration**: Replication factor 3, Min ISR 2

### 04-stream-processing.yaml
**Task 2.1**: Kafka Streams Processing
- **Stream Processor**: 2 replicas for scalability
- **Features**: Stateful stream processing, windowed aggregations
- **Storage**: Local state stores with RocksDB
- **Kafka Connect**: CDC pipeline with Debezium connectors

### 05-data-infrastructure.yaml
**Task 3.1 & 3.2**: Data Layer
- **PostgreSQL**: 
  - Single node StatefulSet
  - Storage: 20Gi persistent volume
  - Automatic replication slot setup for CDC
  - R2DBC connection pooling (HikariCP)
- **Redis**:
  - 3-node cluster
  - LRU eviction policy (maxmemory-policy allkeys-lru)
  - Storage: 5Gi per node
  - Used for distributed caching and rate limiting

### 06-batch-processing.yaml
**Task 4.1 & 4.2**: Batch Processing & Scheduling
- **Batch Processor**: PySpark-based ETL jobs
- **CronJobs**:
  - Daily order aggregation (2 AM) - batch_processor.py
  - Hourly metrics sync (every hour) - scheduled_jobs.py
  - Weekly data cleanup (Sunday 3 AM) - scheduled_jobs.py
- **Features**: Apache Spark 3.5.0 with Python, PostgreSQL integration
- **Image**: apache/spark:3.5.0-python3

### 07-monitoring.yaml
**Task 8.1 & 8.2**: Observability Stack
- **Prometheus**:
  - 2 replicas for high availability
  - Service port: 9090
  - Service discovery for Kubernetes
  - 30-day data retention
  - Alert rules for order service metrics
- **Grafana**:
  - 1 replica
  - Service port: 3000
  - Pre-configured Prometheus datasource
  - LoadBalancer service
  - Default credentials: admin/admin123

### 08-service-mesh.yaml
**Task 5.1**: Istio Service Mesh
- **VirtualService**: Traffic management and canary deployments
- **DestinationRule**: Load balancing and connection pooling
- **RequestAuthentication**: JWT validation
- **AuthorizationPolicy**: Service-to-service authorization
- **PeerAuthentication**: Mutual TLS (mTLS) enforcement
- **Jaeger**: Distributed tracing backend
  - All-in-one deployment
  - Query UI port: 16686
  - Collector port: 14268
  - Agent port: 6831 (UDP)
  - 100% sampling
- **Note**: Requires Istio CRDs installed separately via `istioctl install`

### 09-scaling-policies.yaml
**Task 5.2**: Auto-scaling & Network Policies
- **HPA** (Horizontal Pod Autoscaler):
  - Order Service: 2-10 replicas
  - Stream Processor: 1-5 replicas
  - API Gateway: 1-8 replicas
  - Metrics: CPU, Memory, custom HTTP latency
- **VPA** (Vertical Pod Autoscaler): Right-sizing recommendations
- **NetworkPolicy**: Restrict traffic between services
- **Ingress**: HTTPS termination and routing

### 10-distributed-transactions.yaml
**Task 6.1**: Saga Pattern & Distributed Transactions
- **Saga Coordinator**: Orchestrates multi-service transactions (port 8080)
- **Services**:
  - Payment Service (Service port 8081, container port 8080)
  - Inventory Service (Service port 8082, container port 8080)
  - Shipping Service (Service port 8083, container port 8080)
- **Features**: Event-driven compensation, timeout handling, reactive WebFlux endpoints
- **Note**: All services run on port 8080 internally, exposed via different Service ports for routing

### 11-security.yaml
**Task 9.1 & 9.2**: Zero-Trust Security
- **SPIRE**:
  - Server: Central identity control plane (port 8081)
  - Agents: DaemonSet on each node
  - Workload attestation via Kubernetes ServiceAccounts
  - **Status**: Configuration issues (upstream_bundle_refresh_interval not supported)
- **OPA (Open Policy Agent)**:
  - Policy as code for authorization
  - 2 replicas for HA
  - REST API on port 8181
  - **Status**: Running successfully
- **Vault**:
  - Secret management (port 8200)
  - mTLS certificate storage
  - Database credential rotation
  - **Status**: Image loading issues with Kind cluster
- **Rate Limiting**: Geographic and per-user limits

### 12-performance-optimization.yaml
**Task 10.1 & 10.2**: Database & Stream Optimization
- **Database**:
  - Composite indexes for multi-column queries
  - BRIN indexes for time-series data
  - Materialized views for aggregations
  - Connection pooling (HikariCP)
- **Elasticsearch**: CDC sink for full-text search
- **Backpressure Monitoring**: Reactive stream monitoring
  - Buffer management
  - Drop strategies
  - Latency tracking

## Deployment Instructions

### Step-by-Step Deployment

1. **Verify Prerequisites**
   ```bash
   ./deploy.sh status
   ```

2. **Create Kind Cluster**
   ```bash
   kind create cluster --name reactive-order-cluster
   ```

3. **Deploy Infrastructure**
   ```bash
   kubectl apply -f 00-namespace.yaml
   kubectl apply -f 03-kafka-infrastructure.yaml
   kubectl apply -f 05-data-infrastructure.yaml
   ```

4. **Wait for Infrastructure**
   ```bash
   kubectl get statefulsets -n reactive-order-system -w
   ```

5. **Deploy Applications**
   ```bash
   kubectl apply -f 01-order-service.yaml
   kubectl apply -f 02-api-gateway.yaml
   kubectl apply -f 04-stream-processing.yaml
   ```

6. **Deploy Services**
   ```bash
   kubectl apply -f 10-distributed-transactions.yaml
   ```

7. **Enable Service Mesh** (optional)
   ```bash
   istioctl install --set profile=demo -y
   kubectl apply -f 08-service-mesh.yaml
   ```

8. **Configure Scaling & Security**
   ```bash
   kubectl apply -f 09-scaling-policies.yaml
   kubectl apply -f 11-security.yaml
   ```

9. **Deploy Monitoring**
   ```bash
   kubectl apply -f 07-monitoring.yaml
   ```

### Checking Deployment Status

```bash
# Overall status
kubectl get all -n reactive-order-system

# Pod status
kubectl get pods -n reactive-order-system

# Services
kubectl get svc -n reactive-order-system

# StatefulSets
kubectl get statefulsets -n reactive-order-system

# Deployments
kubectl get deployments -n reactive-order-system
```

## Accessing Services

### API Gateway (Main Entry Point)

```bash
# Get external IP/port
kubectl get svc api-gateway -n reactive-order-system

# Forward local port
kubectl port-forward svc/api-gateway 8080:80 -n reactive-order-system

# Access
curl http://localhost:8080/api/v1/orders
```

### Grafana (Dashboards)

```bash
# Get access URL
kubectl get svc grafana -n monitoring

# Port forward
kubectl port-forward svc/grafana 3000:3000 -n monitoring

# Access
open http://localhost:3000
# Credentials: admin / admin123
```

### Prometheus (Metrics)

```bash
# Port forward
kubectl port-forward svc/prometheus 9090:9090 -n monitoring

# Access
open http://localhost:9090
```

### Jaeger (Tracing)

```bash
# Port forward
kubectl port-forward svc/jaeger 16686:16686 -n istio-system

# Access
open http://localhost:16686
```

### Vault (Secrets)

```bash
# Port forward
kubectl port-forward svc/vault-service 8200:8200 -n reactive-order-system

# Access
open https://localhost:8200
```

### PostgreSQL (Database)

```bash
# Port forward
kubectl port-forward svc/postgres-service 5432:5432 -n reactive-order-system

# Connect
psql -h localhost -U orders_user -d orders_db
# Password: orders_password
```

### Redis (Cache)

```bash
# Port forward
kubectl port-forward svc/redis-service 6379:6379 -n reactive-order-system

# Connect
redis-cli -h localhost
```

### Elasticsearch (Search)

```bash
# Port forward
kubectl port-forward svc/elasticsearch 9200:9200 -n reactive-order-system

# Access
curl http://localhost:9200/_cluster/health
```

## Monitoring & Observability

### Metrics

The system automatically exports metrics to Prometheus:
- HTTP request latency (histogram)
- Request count (counter)
- Active connections
- Kafka consumer lag
- Database query time
- Cache hit ratio
- JVM metrics (memory, GC)

### Dashboards

Create Grafana dashboards for:
- Order service latency and throughput
- Kafka topic lag
- Database connection pool utilization
- Redis memory usage
- API gateway rate limiting

### Alerts

Configured alerts for:
- Order Service high latency (P95 > 1s)
- High error rate (> 5%)
- Kafka consumer lag (> 10k)
- PostgreSQL disk usage (> 80%)
- Redis memory high (> 90%)

### Traces

Enable tracing in services:
```yaml
- Enable OpenTelemetry instrumentation
- Propagate trace context via HTTP headers
- Export spans to Jaeger
- Correlate with logs using trace ID
```

## Troubleshooting

### Pod Not Starting

```bash
# Check pod logs
kubectl logs <pod-name> -n reactive-order-system

# Check events
kubectl describe pod <pod-name> -n reactive-order-system

# Check resource requests/limits
kubectl top pods -n reactive-order-system
```

### Service Connectivity Issues

```bash
# Test DNS resolution
kubectl run -it --rm debug --image=nicolaka/netshoot --restart=Never -- bash
nslookup order-service.reactive-order-system.svc.cluster.local

# Check network policies
kubectl get networkpolicy -n reactive-order-system
```

### Database Issues

```bash
# Connect to PostgreSQL
kubectl exec -it postgres-0 -n reactive-order-system -- psql -U postgres

# Check databases
\l

# Check replication slots
SELECT slot_name, plugin, slot_type FROM pg_replication_slots;
```

### Kafka Issues

```bash
# Check broker logs
kubectl logs kafka-0 -n reactive-order-system

# List topics
kubectl exec kafka-0 -n reactive-order-system -- \
  /opt/kafka/bin/kafka-topics.sh \
  --list \
  --bootstrap-server localhost:9092

# Check consumer groups
kubectl exec kafka-0 -n reactive-order-system -- \
  /opt/kafka/bin/kafka-consumer-groups.sh \
  --list \
  --bootstrap-server localhost:9092
```

### High Memory Usage

```bash
# Check HPA status
kubectl get hpa -n reactive-order-system

# Check VPA recommendations
kubectl get vpa -n reactive-order-system

# Check pod resource usage
kubectl top pods -n reactive-order-system --sort-by=memory
```

### Certificate/TLS Issues

```bash
# Check Vault status
kubectl port-forward svc/vault-service 8200:8200 -n reactive-order-system
curl https://localhost:8200/v1/sys/health --insecure

# Check SPIRE server
kubectl logs -f deployment/spire-server -n spire

# Check SPIRE agents
kubectl logs -f daemonset/spire-agent -n spire
```

## Environment Variables

Key environment variables used in deployments:

```bash
# Database
SPRING_DATASOURCE_URL=jdbc:postgresql://postgres-service:5432/orders_db
SPRING_DATASOURCE_USERNAME=orders_user
SPRING_DATASOURCE_PASSWORD=orders_password

# Kafka
SPRING_KAFKA_BOOTSTRAP_SERVERS=kafka-service:9092

# Redis
SPRING_REDIS_HOST=redis-service
SPRING_REDIS_PORT=6379

# Monitoring
MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE=metrics,health,prometheus

# JVM
JAVA_OPTS=-Xms256m -Xmx512m -XX:+UseG1GC
```

## Advanced Configuration

### Modify Resource Limits

Edit deployment files to adjust CPU/memory:
```yaml
resources:
  requests:
    memory: "512Mi"
    cpu: "500m"
  limits:
    memory: "1Gi"
    cpu: "1000m"
```

### Scale Services Manually

```bash
kubectl scale deployment order-service --replicas=5 -n reactive-order-system
```

### Update Image

```bash
kubectl set image deployment/order-service \
  order-service=order-service:v2 \
  -n reactive-order-system
```

### Enable Debug Logging

```bash
kubectl set env deployment/order-service \
  LOG_LEVEL=DEBUG \
  -n reactive-order-system
```

## Cleanup

### Delete Specific Resources

```bash
kubectl delete deployment order-service -n reactive-order-system
```

### Delete Entire Namespace

```bash
kubectl delete namespace reactive-order-system
```

### Delete Kind Cluster

```bash
kind delete cluster --name reactive-order-cluster
```

## Common Use Cases

### Adding a New Microservice

1. Create ConfigMap with application configuration
2. Create Deployment with service definition
3. Create Service for communication
4. Add NetworkPolicy for security
5. Add HPA for scaling
6. Update API Gateway routing rules

### Deploying New Version

```bash
# Build and push image
docker build -t order-service:v2 .
docker tag order-service:v2 myregistry/order-service:v2
docker push myregistry/order-service:v2

# Update deployment
kubectl set image deployment/order-service \
  order-service=myregistry/order-service:v2 \
  -n reactive-order-system

# Check rollout
kubectl rollout status deployment/order-service -n reactive-order-system
```

### Backup Database

```bash
kubectl exec postgres-0 -n reactive-order-system -- \
  pg_dump -U postgres orders_db > orders_db_backup.sql
```

### View Logs

```bash
# Real-time logs
kubectl logs -f deployment/order-service -n reactive-order-system

# All pod logs
kubectl logs -l app=order-service -n reactive-order-system

# Previous pod logs
kubectl logs deployment/order-service --previous -n reactive-order-system
```

## Performance Tuning

### Database Tuning

```sql
-- Check slow queries
SELECT * FROM pg_stat_statements ORDER BY mean_exec_time DESC LIMIT 10;

-- Create missing indexes
CREATE INDEX idx_orders_customer_id ON orders(customer_id);

-- Analyze table statistics
ANALYZE orders;

-- Vacuum for cleanup
VACUUM ANALYZE orders;
```

### Kafka Tuning

```bash
# Increase throughput
kafka_num_partitions: 6
kafka_replication_factor: 3
log.flush.interval.ms: 10000

# Monitor lag
kafka-consumer-groups.sh --describe --bootstrap-server kafka:9092 --group stream-processor
```

### Redis Optimization

```bash
# Monitor commands
redis-cli MONITOR

# Check memory usage
redis-cli INFO memory

# Analyze key patterns
redis-cli --scan --pattern 'order:*'
```

## Support & Documentation

- Kubernetes: https://kubernetes.io/docs/
- Spring Boot: https://spring.io/projects/spring-boot
- Kafka: https://kafka.apache.org/documentation/
- PostgreSQL: https://www.postgresql.org/docs/
- Redis: https://redis.io/documentation
- Istio: https://istio.io/latest/docs/
- Prometheus: https://prometheus.io/docs/
- Grafana: https://grafana.com/docs/
- Jaeger: https://www.jaegertracing.io/docs/

## License

All manifests are provided as-is for the reactive order processing system.
