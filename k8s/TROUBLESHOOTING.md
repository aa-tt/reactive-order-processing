# Troubleshooting Guide

## Common Issues & Solutions

### 1. Pod Not Starting

**Problem**: Pod stuck in Pending/CrashLoopBackOff

```bash
# Check pod status
kubectl describe pod <pod-name> -n reactive-order-system

# Check logs
kubectl logs <pod-name> -n reactive-order-system
kubectl logs <pod-name> -n reactive-order-system --previous

# Common causes:
# - Insufficient resources: kubectl top nodes
# - Image not found: kubectl get pods -o wide
# - Init container failed: kubectl logs <pod> -c init-container
```

**Solution**:
```bash
# Increase cluster resources
kind delete cluster --name reactive-order-cluster
kind create cluster --name reactive-order-cluster --config k8s/kind-config.yaml

# Check node capacity
kubectl describe nodes

# Adjust resource limits
kubectl edit deployment order-service -n reactive-order-system
# Reduce requests/limits if needed
```

### 2. Database Connection Failures

**Problem**: Connection refused to postgres-service:5432

```bash
# Check PostgreSQL pod
kubectl get pod postgres-0 -n reactive-order-system
kubectl logs postgres-0 -n reactive-order-system

# Test connectivity
kubectl run -it --rm debug --image=postgres:15 --restart=Never -- \
  psql -h postgres-service -U postgres -d orders_db -c "SELECT version();"

# Check credentials
kubectl get secret postgres-secret -n reactive-order-system -o yaml
```

**Solution**:
```bash
# Initialize database
kubectl delete pod postgres-0 -n reactive-order-system
# Pod will restart with init scripts

# Check PostgreSQL is ready
kubectl wait --for=condition=ready pod -l app=postgres \
  -n reactive-order-system --timeout=300s

# Verify databases
kubectl exec postgres-0 -n reactive-order-system -- psql -U postgres -l
```

### 3. Kafka Connection Issues

**Problem**: Kafka broker unreachable

```bash
# Check Kafka pods
kubectl get statefulsets kafka -n reactive-order-system
kubectl logs kafka-0 -n reactive-order-system

# Test broker connectivity
kubectl run -it --rm debug --image=confluentinc/cp-kafka:7.5.0 --restart=Never -- \
  /opt/kafka/bin/kafka-broker-api-versions.sh \
  --bootstrap-server kafka-service:9092
```

**Solution**:
```bash
# Scale down and restart
kubectl scale statefulset kafka --replicas=0 -n reactive-order-system
kubectl scale statefulset zookeeper --replicas=0 -n reactive-order-system

# Wait for all pods to terminate
kubectl wait --for=delete pod -l app=kafka \
  -n reactive-order-system --timeout=60s

# Scale back up
kubectl scale statefulset zookeeper --replicas=3 -n reactive-order-system
kubectl scale statefulset kafka --replicas=3 -n reactive-order-system

# Wait for ready
kubectl wait --for=condition=ready pod -l app=kafka \
  -n reactive-order-system --timeout=300s
```

### 4. Memory Issues

**Problem**: Pods getting OOMKilled

```bash
# Check memory usage
kubectl top pods -n reactive-order-system --sort-by=memory

# Check limits
kubectl describe pod <pod-name> -n reactive-order-system | grep -A 5 "Limits"

# Check node memory
kubectl describe nodes
```

**Solution**:
```bash
# Update resource limits
kubectl set resources deployment order-service \
  --limits=memory=1Gi,cpu=1000m \
  --requests=memory=512Mi,cpu=500m \
  -n reactive-order-system

# Or edit directly
kubectl edit deployment order-service -n reactive-order-system

# Check if VPA recommends changes
kubectl get vpa -n reactive-order-system
kubectl describe vpa order-service-vpa -n reactive-order-system
```

### 5. High CPU Usage

**Problem**: Containers consuming excessive CPU

```bash
# Monitor CPU
kubectl top pods -n reactive-order-system --sort-by=cpu

# Check HPA status
kubectl get hpa -n reactive-order-system
kubectl describe hpa order-service-hpa -n reactive-order-system

# View scaling events
kubectl get events -n reactive-order-system --sort-by='.lastTimestamp'
```

**Solution**:
```bash
# Check application configuration
kubectl get configmap order-service-config -n reactive-order-system -o yaml

# Reduce thread count if needed
kubectl edit configmap order-service-config -n reactive-order-system

# Increase HPA max replicas
kubectl patch hpa order-service-hpa -n reactive-order-system \
  --type='json' -p='[{"op": "replace", "path": "/spec/maxReplicas", "value":15}]'
```

### 6. Service Discovery Issues

**Problem**: Services can't reach each other

```bash
# Test DNS resolution
kubectl run -it --rm debug --image=nicolaka/netshoot --restart=Never -- bash

# Inside pod:
nslookup order-service.reactive-order-system.svc.cluster.local
curl -v http://order-service:8080/actuator/health
```

**Solution**:
```bash
# Check CoreDNS
kubectl get deployment coredns -n kube-system
kubectl logs -f deployment/coredns -n kube-system

# Check network connectivity
kubectl run -it --rm debug --image=nicolaka/netshoot --restart=Never -- \
  tcpdump -i eth0 -n host order-service
```

### 7. Redis Cluster Issues

**Problem**: Redis cluster not forming

```bash
# Check Redis pods
kubectl get statefulsets redis -n reactive-order-system
kubectl logs redis-0 -n reactive-order-system

# Test Redis connectivity
kubectl run -it --rm debug --image=redis:7 --restart=Never -- \
  redis-cli -h redis-service CLUSTER INFO
```

**Solution**:
```bash
# Initialize cluster manually
kubectl exec redis-0 -n reactive-order-system -- redis-cli CLUSTER NODES

# Or recreate
kubectl delete statefulset redis -n reactive-order-system
kubectl apply -f k8s/05-data-infrastructure.yaml

# Wait for ready
kubectl wait --for=condition=ready pod -l app=redis \
  -n reactive-order-system --timeout=300s
```

### 8. Elasticsearch Issues

**Problem**: Elasticsearch unhealthy or unsharded

```bash
# Check cluster health
kubectl exec elasticsearch-0 -n reactive-order-system -- \
  curl -s http://localhost:9200/_cluster/health | jq

# Check indices
kubectl exec elasticsearch-0 -n reactive-order-system -- \
  curl -s http://localhost:9200/_cat/indices?v
```

**Solution**:
```bash
# Increase heap size if needed
kubectl edit statefulset elasticsearch -n reactive-order-system

# Add to env:
# - name: ES_JAVA_OPTS
#   value: "-Xms1g -Xmx1g"

# Restart
kubectl delete pod elasticsearch-0 -n reactive-order-system
```

### 9. Monitoring Not Working

**Problem**: Prometheus not scraping metrics

```bash
# Check Prometheus targets
kubectl port-forward svc/prometheus 9090:9090 -n monitoring
# Visit http://localhost:9090/targets

# Check metrics endpoint
kubectl port-forward svc/order-service 8080:8080 -n reactive-order-system
curl http://localhost:8080/actuator/prometheus
```

**Solution**:
```bash
# Verify ServiceMonitor or Prometheus config
kubectl get prometheus -n monitoring
kubectl describe prometheus -n monitoring

# Check Prometheus ConfigMap
kubectl get configmap prometheus-config -n monitoring -o yaml

# Reload Prometheus
kubectl delete pod -l app=prometheus -n monitoring
```

### 10. Certificate/TLS Issues

**Problem**: mTLS connections failing

```bash
# Check SPIRE server
kubectl logs -f deployment/spire-server -n spire

# Check SPIRE agents
kubectl logs -f daemonset/spire-agent -n spire

# Verify certificates
kubectl exec -it order-service-0 -n reactive-order-system -- bash
# Inside: ls -la /var/run/spire/sockets/
```

**Solution**:
```bash
# Restart SPIRE components
kubectl rollout restart deployment/spire-server -n spire
kubectl rollout restart daemonset/spire-agent -n spire

# Check mTLS policy
kubectl get peerauthentication -n reactive-order-system
kubectl describe peerauthentication default -n reactive-order-system
```

## Performance Troubleshooting

### Slow Queries

```bash
# Connect to PostgreSQL
kubectl exec -it postgres-0 -n reactive-order-system -- psql -U postgres

# Enable query logging
ALTER SYSTEM SET log_min_duration_statement = 1000;
SELECT pg_reload_conf();

# Check slow logs
kubectl logs postgres-0 -n reactive-order-system | grep "duration:"

# Analyze query plan
EXPLAIN ANALYZE SELECT * FROM orders WHERE customer_id = 123;
```

### Kafka Lag

```bash
# Check consumer group
kubectl exec kafka-0 -n reactive-order-system -- \
  /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 \
  --group stream-processor \
  --describe

# Monitor lag
watch -n 5 'kubectl exec kafka-0 -n reactive-order-system -- \
  /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 \
  --group stream-processor \
  --describe'
```

### Cache Hit Ratio

```bash
# Connect to Redis
kubectl run -it --rm debug --image=redis:7 --restart=Never -- \
  redis-cli -h redis-service

# Inside Redis CLI:
INFO stats
# Check: keyspace_hits, keyspace_misses

# Calculate hit ratio
(hits / (hits + misses)) * 100
```

## Debugging Commands

### Complete Pod Status

```bash
# Full pod information
kubectl describe pod <pod-name> -n reactive-order-system

# Pod logs with timestamps
kubectl logs <pod-name> -n reactive-order-system --timestamps=true

# Follow logs
kubectl logs -f <pod-name> -n reactive-order-system

# Previous pod logs (if restarted)
kubectl logs <pod-name> -n reactive-order-system --previous
```

### Network Debugging

```bash
# Deploy debugging pod
kubectl run -it --rm debug --image=nicolaka/netshoot --restart=Never -- bash

# Inside debug pod:
# DNS test
nslookup order-service

# Connectivity test
curl http://order-service:8080/actuator/health

# Port scanning
nc -zv order-service 8080

# Traffic capture
tcpdump -i eth0 -n host order-service
```

### Storage Debugging

```bash
# Check PVCs
kubectl get pvc -n reactive-order-system

# Check usage
kubectl exec postgres-0 -n reactive-order-system -- df -h /var/lib/postgresql/data

# Describe PVC
kubectl describe pvc postgres-data-postgres-0 -n reactive-order-system
```

### RBAC Debugging

```bash
# Check if service account can access resource
kubectl auth can-i create deployments --as=system:serviceaccount:reactive-order-system:order-service

# Check role bindings
kubectl get rolebindings -n reactive-order-system
kubectl describe rolebinding order-service -n reactive-order-system

# Check service account permissions
kubectl get role -n reactive-order-system
kubectl describe role order-service -n reactive-order-system
```

## Cleanup & Reset

### Remove Deployment

```bash
# Delete specific deployment
kubectl delete deployment order-service -n reactive-order-system

# Delete with cascade (deletes owned resources)
kubectl delete deployment order-service -n reactive-order-system --cascade=background

# Delete entire namespace
kubectl delete namespace reactive-order-system

# Recreate from manifests
kubectl apply -f k8s/01-order-service.yaml
```

### Reset Stateful Components

```bash
# Delete and recreate StatefulSet (keeps data)
kubectl delete statefulset postgres -n reactive-order-system --cascade=orphaned
kubectl apply -f k8s/05-data-infrastructure.yaml

# Delete with data
kubectl delete statefulset postgres -n reactive-order-system
kubectl delete pvc -l app=postgres -n reactive-order-system

# Purge all
kubectl delete all,pvc,pv -n reactive-order-system
```

### Complete Cluster Reset

```bash
# Delete Kind cluster
kind delete cluster --name reactive-order-cluster

# Recreate
kind create cluster --name reactive-order-cluster --config k8s/kind-config.yaml

# Redeploy
./k8s/deploy.sh deploy
```

## Health Check Tests

```bash
# Order Service health
kubectl exec order-service-0 -n reactive-order-system -- \
  curl -s http://localhost:8080/actuator/health | jq

# API Gateway health
kubectl exec api-gateway-0 -n reactive-order-system -- \
  curl -s http://localhost:8080/actuator/health | jq

# Stream Processor health
kubectl exec stream-processor-0 -n reactive-order-system -- \
  curl -s http://localhost:8080/actuator/health | jq

# Database connectivity
kubectl exec postgres-0 -n reactive-order-system -- \
  psql -U postgres -d orders_db -c "SELECT 1"

# Kafka connectivity
kubectl exec kafka-0 -n reactive-order-system -- \
  /opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:9092

# Redis connectivity
kubectl exec redis-0 -n reactive-order-system -- \
  redis-cli ping
```

## Support Resources

- **Kubernetes Docs**: https://kubernetes.io/docs/
- **kubectl Cheat Sheet**: https://kubernetes.io/docs/reference/kubectl/cheatsheet/
- **Kind Issues**: https://kind.sigs.k8s.io/docs/user/known-issues/
- **Spring Boot**: https://spring.io/projects/spring-boot
- **Prometheus**: https://prometheus.io/docs/prometheus/latest/querying/basics/
- **Grafana**: https://grafana.com/docs/grafana/latest/
