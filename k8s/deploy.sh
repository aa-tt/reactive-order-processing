#!/bin/bash

# Reactive Order Processing System - Kubernetes Deployment Script
# This script deploys all infrastructure and services to a Kubernetes cluster using Kind

set -e

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# Configuration
CLUSTER_NAME=${CLUSTER_NAME:-"reactive-order-cluster"}
K8S_VERSION=${K8S_VERSION:-"v1.27"}
NAMESPACE=${NAMESPACE:-"reactive-order-system"}
MONITORING_NAMESPACE="monitoring"

echo -e "${GREEN}=== Reactive Order Processing System Deployment ===${NC}"

# Function to check if command exists
command_exists() {
    command -v "$1" >/dev/null 2>&1
}

# Function to check prerequisites
check_prerequisites() {
    echo -e "${YELLOW}Checking prerequisites...${NC}"
    
    if ! command_exists kind; then
        echo -e "${RED}kind is not installed. Install it from https://kind.sigs.k8s.io${NC}"
        exit 1
    fi
    
    if ! command_exists kubectl; then
        echo -e "${RED}kubectl is not installed. Install it from https://kubernetes.io/docs/tasks/tools${NC}"
        exit 1
    fi
    
    if ! command_exists docker; then
        echo -e "${RED}Docker is not installed. Install it from https://www.docker.com${NC}"
        exit 1
    fi
    
    echo -e "${GREEN}✓ All prerequisites met${NC}"
}

# Function to create Kind cluster
create_kind_cluster() {
    echo -e "${YELLOW}Creating Kind cluster...${NC}"
    
    if kind get clusters | grep -q "^$CLUSTER_NAME$"; then
        echo -e "${YELLOW}Cluster $CLUSTER_NAME already exists. Skipping creation.${NC}"
    else
        cat > /tmp/kind-config.yaml <<EOF
kind: Cluster
apiVersion: kind.x-k8s.io/v1alpha4
name: $CLUSTER_NAME
nodes:
- role: control-plane
  extraPortMappings:
  - containerPort: 80
    hostPort: 80
    protocol: TCP
  - containerPort: 443
    hostPort: 443
    protocol: TCP
  - containerPort: 3000
    hostPort: 3000
    protocol: TCP
  - containerPort: 6831
    hostPort: 6831
    protocol: UDP
- role: worker
- role: worker
- role: worker
EOF
        kind create cluster --config /tmp/kind-config.yaml --image kindest/node:$K8S_VERSION
        echo -e "${GREEN}✓ Kind cluster created${NC}"
    fi
}

# Function to wait for deployment
wait_for_deployment() {
    local ns=$1
    local deployment=$2
    local timeout=${3:-300}
    
    echo -e "${YELLOW}Waiting for $deployment in namespace $ns...${NC}"
    kubectl rollout status deployment/$deployment -n $ns --timeout=${timeout}s
}

# Function to wait for statefulset
wait_for_statefulset() {
    local ns=$1
    local statefulset=$2
    local timeout=${3:-300}
    
    echo -e "${YELLOW}Waiting for $statefulset in namespace $ns...${NC}"
    kubectl rollout status statefulset/$statefulset -n $ns --timeout=${timeout}s
}

# Function to install Istio
install_istio() {
    echo -e "${YELLOW}Installing Istio service mesh...${NC}"
    
    if command_exists istioctl; then
        istioctl install --set profile=demo -y
        echo -e "${GREEN}✓ Istio installed${NC}"
        
        # Enable sidecar injection
        kubectl label namespace $NAMESPACE istio-injection=enabled --overwrite
    else
        echo -e "${RED}istioctl not found. Install Istio from https://istio.io/latest/docs/setup/getting-started/${NC}"
    fi
}

# Function to create storage classes
create_storage_classes() {
    echo -e "${YELLOW}Creating storage classes...${NC}"
    
    kubectl apply -f - <<EOF
apiVersion: storage.k8s.io/v1
kind: StorageClass
metadata:
  name: local-storage
provisioner: kubernetes.io/no-provisioner
volumeBindingMode: WaitForFirstConsumer
---
apiVersion: storage.k8s.io/v1
kind: StorageClass
metadata:
  name: fast-storage
provisioner: kubernetes.io/no-provisioner
volumeBindingMode: WaitForFirstConsumer
EOF
    
    echo -e "${GREEN}✓ Storage classes created${NC}"
}

# Function to deploy monitoring stack
deploy_monitoring() {
    echo -e "${YELLOW}Deploying monitoring stack...${NC}"
    
    kubectl apply -f k8s/00-namespace.yaml
    kubectl apply -f k8s/07-monitoring.yaml
    
    wait_for_deployment $MONITORING_NAMESPACE prometheus 300
    wait_for_deployment $MONITORING_NAMESPACE grafana 300
    
    echo -e "${GREEN}✓ Monitoring stack deployed${NC}"
}

# Function to deploy infrastructure
deploy_infrastructure() {
    echo -e "${YELLOW}Deploying infrastructure components...${NC}"
    
    # Deploy namespaces
    kubectl apply -f k8s/00-namespace.yaml
    
    # Deploy security
    kubectl apply -f k8s/11-security.yaml
    
    # Deploy PostgreSQL
    kubectl apply -f k8s/05-data-infrastructure.yaml
    wait_for_statefulset $NAMESPACE postgres 300
    echo -e "${GREEN}✓ PostgreSQL deployed${NC}"
    
    # Deploy Kafka & Zookeeper
    kubectl apply -f k8s/03-kafka-infrastructure.yaml
    wait_for_statefulset $NAMESPACE zookeeper 300
    wait_for_statefulset $NAMESPACE kafka 300
    echo -e "${GREEN}✓ Kafka & Zookeeper deployed${NC}"
    
    # Deploy Redis
    wait_for_statefulset $NAMESPACE redis 300
    echo -e "${GREEN}✓ Redis deployed${NC}"
}

# Function to deploy applications
deploy_applications() {
    echo -e "${YELLOW}Deploying applications...${NC}"
    
    # Deploy API Gateway
    kubectl apply -f k8s/02-api-gateway.yaml
    wait_for_deployment $NAMESPACE api-gateway 300
    echo -e "${GREEN}✓ API Gateway deployed${NC}"
    
    # Deploy Order Service
    kubectl apply -f k8s/01-order-service.yaml
    wait_for_deployment $NAMESPACE order-service 300
    echo -e "${GREEN}✓ Order Service deployed${NC}"
    
    # Deploy Stream Processing
    kubectl apply -f k8s/04-stream-processing.yaml
    wait_for_deployment $NAMESPACE stream-processor 300
    kubectl apply -f k8s/04-stream-processing.yaml
    echo -e "${GREEN}✓ Stream Processor deployed${NC}"
    
    # Deploy Batch Processing
    kubectl apply -f k8s/06-batch-processing.yaml
    echo -e "${GREEN}✓ Batch Processor deployed${NC}"
    
    # Deploy Distributed Transactions
    kubectl apply -f k8s/10-distributed-transactions.yaml
    wait_for_deployment $NAMESPACE saga-coordinator 300
    wait_for_deployment $NAMESPACE payment-service 300
    wait_for_deployment $NAMESPACE inventory-service 300
    wait_for_deployment $NAMESPACE shipping-service 300
    echo -e "${GREEN}✓ Distributed transaction services deployed${NC}"
    
    # Deploy Performance Optimization
    kubectl apply -f k8s/12-performance-optimization.yaml
    wait_for_statefulset $NAMESPACE elasticsearch 300
    echo -e "${GREEN}✓ Performance optimization components deployed${NC}"
    
    # Scale down services to 1 replica for memory optimization in local clusters
    echo -e "${YELLOW}Scaling services to 1 replica for memory optimization...${NC}"
    kubectl scale deployment/api-gateway --replicas=1 -n $NAMESPACE
    kubectl scale deployment/order-service --replicas=1 -n $NAMESPACE
    kubectl scale deployment/saga-coordinator --replicas=1 -n $NAMESPACE
    kubectl scale deployment/payment-service --replicas=1 -n $NAMESPACE
    kubectl scale deployment/inventory-service --replicas=1 -n $NAMESPACE
    kubectl scale deployment/shipping-service --replicas=1 -n $NAMESPACE
    echo -e "${GREEN}✓ Services scaled to 1 replica${NC}"
}

# Function to configure service mesh
configure_service_mesh() {
    echo -e "${YELLOW}Configuring service mesh policies...${NC}"
    
    kubectl apply -f k8s/08-service-mesh.yaml
    echo -e "${GREEN}✓ Service mesh configured${NC}"
}

# Function to configure scaling policies
configure_scaling() {
    echo -e "${YELLOW}Configuring auto-scaling policies...${NC}"
    
    kubectl apply -f k8s/09-scaling-policies.yaml
    echo -e "${GREEN}✓ Scaling policies configured${NC}"
}

# Function to display deployment summary
display_summary() {
    echo -e "${GREEN}"
    echo "=================================="
    echo "Deployment Complete!"
    echo "=================================="
    echo -e "${NC}"
    
    echo -e "${YELLOW}Service Endpoints:${NC}"
    echo ""
    
    echo "API Gateway:"
    kubectl get svc api-gateway -n $NAMESPACE -o wide
    echo ""
    
    echo "Prometheus:"
    kubectl get svc prometheus -n $MONITORING_NAMESPACE -o wide
    echo ""
    
    echo "Grafana:"
    kubectl get svc grafana -n $MONITORING_NAMESPACE -o wide
    echo ""
    
    echo "Jaeger (Tracing):"
    kubectl get svc jaeger -n istio-system -o wide
    echo ""
    
    echo -e "${YELLOW}Useful Commands:${NC}"
    echo "kubectl get pods -n $NAMESPACE"
    echo "kubectl get svc -n $NAMESPACE"
    echo "kubectl logs -f deployment/order-service -n $NAMESPACE"
    echo "kubectl port-forward svc/grafana 3000:3000 -n $MONITORING_NAMESPACE"
    echo "kubectl port-forward svc/prometheus 9090:9090 -n $MONITORING_NAMESPACE"
    echo "istioctl analyze"
    echo ""
    
    echo -e "${YELLOW}Next Steps:${NC}"
    echo "1. Build and push Docker images for services"
    echo "2. Update image references in manifests"
    echo "3. Configure Grafana dashboards"
    echo "4. Set up alerting rules"
    echo "5. Configure Vault for secrets management"
    echo ""
}

# Function to cleanup
cleanup() {
    echo -e "${YELLOW}Cleaning up...${NC}"
    kind delete cluster --name $CLUSTER_NAME
    echo -e "${GREEN}✓ Cluster deleted${NC}"
}

# Main execution
main() {
    case "${1:-deploy}" in
        deploy)
            check_prerequisites
            create_kind_cluster
            create_storage_classes
            deploy_infrastructure
            deploy_applications
            install_istio
            configure_service_mesh
            configure_scaling
            deploy_monitoring
            display_summary
            ;;
        cleanup)
            cleanup
            ;;
        status)
            echo "Cluster Status:"
            kubectl get nodes
            echo ""
            echo "Namespaces:"
            kubectl get ns
            echo ""
            echo "Services:"
            kubectl get svc -n $NAMESPACE
            kubectl get svc -n $MONITORING_NAMESPACE
            ;;
        logs)
            kubectl logs -f deployment/order-service -n $NAMESPACE
            ;;
        *)
            echo "Usage: $0 {deploy|cleanup|status|logs}"
            echo ""
            echo "Commands:"
            echo "  deploy    - Deploy all infrastructure and applications"
            echo "  cleanup   - Delete the Kind cluster"
            echo "  status    - Show cluster status"
            echo "  logs      - Show order-service logs"
            exit 1
            ;;
    esac
}

main "$@"
