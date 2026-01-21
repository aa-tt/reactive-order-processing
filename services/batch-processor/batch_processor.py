#!/usr/bin/env python3
"""
Task 4.1: Lambda Architecture - Batch Processing Layer (Historical Data)
Processes accumulated order data using Spark for batch analytics and aggregations.
"""

import sys
import os
from datetime import datetime, timedelta
from pyspark.sql import SparkSession
from pyspark.sql.functions import (
    col, sum as spark_sum, avg, count, max as spark_max, 
    min as spark_min, window, date_format, to_date
)
import logging

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)


class BatchProcessor:
    """Historical order data batch processor using Spark Lambda Architecture"""
    
    def __init__(self, postgres_host, postgres_port, postgres_db, 
                 postgres_user, postgres_password):
        self.postgres_host = postgres_host
        self.postgres_port = postgres_port
        self.postgres_db = postgres_db
        self.postgres_user = postgres_user
        self.postgres_password = postgres_password
        
        self.spark = self._create_spark_session()
        
    def _create_spark_session(self):
        """Initialize Spark session with PostgreSQL JDBC driver"""
        return SparkSession.builder \
            .appName("reactive-batch-processor") \
            .config("spark.driver.memory", "2g") \
            .config("spark.executor.memory", "1g") \
            .config("spark.sql.adaptive.enabled", "true") \
            .config("spark.sql.adaptive.coalescePartitions.enabled", "true") \
            .getOrCreate()
    
    def _get_jdbc_url(self):
        """Build PostgreSQL JDBC connection URL"""
        return f"jdbc:postgresql://{self.postgres_host}:{self.postgres_port}/{self.postgres_db}"
    
    def read_orders_from_postgres(self, table_name="orders"):
        """Read historical orders from PostgreSQL"""
        try:
            df = self.spark.read \
                .format("jdbc") \
                .option("url", self._get_jdbc_url()) \
                .option("dbtable", table_name) \
                .option("user", self.postgres_user) \
                .option("password", self.postgres_password) \
                .option("driver", "org.postgresql.Driver") \
                .option("numPartitions", "4") \
                .load()
            logger.info(f"Loaded {df.count()} orders from {table_name}")
            return df
        except Exception as e:
            logger.error(f"Failed to read orders: {e}")
            raise
    
    def aggregate_orders_by_day(self, orders_df):
        """
        Task 4.1.1: Aggregate orders by date
        Computes daily metrics: count, total value, avg order value
        """
        logger.info("Aggregating orders by day...")
        
        daily_stats = orders_df \
            .filter(col("created_at").isNotNull()) \
            .withColumn("order_date", to_date(col("created_at"))) \
            .groupBy("order_date") \
            .agg(
                count(col("id")).alias("order_count"),
                spark_sum(col("total_amount")).alias("total_revenue"),
                avg(col("total_amount")).alias("avg_order_value"),
                spark_min(col("total_amount")).alias("min_order_value"),
                spark_max(col("total_amount")).alias("max_order_value"),
                count(col("distinct user_id")).alias("unique_customers")
            ) \
            .orderBy(col("order_date").desc())
        
        daily_stats.show(10)
        return daily_stats
    
    def aggregate_orders_by_status(self, orders_df):
        """
        Task 4.1.2: Order status distribution
        Analyzes orders by status and calculates metrics per status
        """
        logger.info("Aggregating orders by status...")
        
        status_stats = orders_df \
            .groupBy("status") \
            .agg(
                count(col("id")).alias("order_count"),
                avg(col("total_amount")).alias("avg_value"),
                spark_sum(col("total_amount")).alias("total_value"),
                count(col("distinct user_id")).alias("unique_users"),
                avg(col("quantity")).alias("avg_items")
            ) \
            .orderBy(col("order_count").desc())
        
        status_stats.show()
        return status_stats
    
    def aggregate_orders_by_customer(self, orders_df):
        """
        Task 4.1.3: Customer lifetime value analysis
        Calculates RFM metrics: Recency, Frequency, Monetary value per customer
        """
        logger.info("Calculating customer lifetime metrics...")
        
        max_date = orders_df.agg(spark_max(col("created_at"))).collect()[0][0]
        
        customer_metrics = orders_df \
            .groupBy("user_id") \
            .agg(
                count(col("id")).alias("purchase_frequency"),
                spark_sum(col("total_amount")).alias("customer_lifetime_value"),
                avg(col("total_amount")).alias("avg_purchase_value"),
                max(col("created_at")).alias("last_purchase_date"),
                min(col("created_at")).alias("first_purchase_date")
            ) \
            .withColumn("days_since_purchase", 
                       (col(lit(max_date)).cast("long") - col("last_purchase_date").cast("long")) / 86400)
        
        customer_metrics.show(10)
        return customer_metrics
    
    def aggregate_orders_by_category(self, orders_df):
        """
        Task 4.1.4: Product category analysis
        Groups orders by category and analyzes purchasing patterns
        """
        logger.info("Aggregating orders by product category...")
        
        category_stats = orders_df \
            .filter(col("category").isNotNull()) \
            .groupBy("category") \
            .agg(
                count(col("id")).alias("order_count"),
                spark_sum(col("total_amount")).alias("revenue"),
                avg(col("total_amount")).alias("avg_order_value"),
                spark_sum(col("quantity")).alias("total_items_sold"),
                count(col("distinct user_id")).alias("unique_customers")
            ) \
            .withColumn("revenue_share", 
                       col("revenue") / spark_sum("revenue").over(Window.partitionBy())) \
            .orderBy(col("revenue").desc())
        
        category_stats.show()
        return category_stats
    
    def save_aggregation_results(self, df, table_name, mode="overwrite"):
        """Save aggregation results back to PostgreSQL"""
        try:
            df.write \
                .format("jdbc") \
                .option("url", self._get_jdbc_url()) \
                .option("dbtable", table_name) \
                .option("user", self.postgres_user) \
                .option("password", self.postgres_password) \
                .option("driver", "org.postgresql.Driver") \
                .mode(mode) \
                .save()
            logger.info(f"Saved results to {table_name}")
        except Exception as e:
            logger.error(f"Failed to save results: {e}")
            raise
    
    def run_daily_batch(self):
        """
        Task 4.2.1: Execute daily batch processing
        Aggregates all historical data and updates analytics tables
        """
        logger.info("Starting daily batch processing...")
        
        try:
            # Read historical orders
            orders_df = self.read_orders_from_postgres("orders")
            
            # Generate aggregations
            daily_agg = self.aggregate_orders_by_day(orders_df)
            self.save_aggregation_results(daily_agg, "daily_order_analytics", "overwrite")
            
            status_agg = self.aggregate_orders_by_status(orders_df)
            self.save_aggregation_results(status_agg, "order_status_analytics", "overwrite")
            
            customer_agg = self.aggregate_orders_by_customer(orders_df)
            self.save_aggregation_results(customer_agg, "customer_lifetime_value", "overwrite")
            
            category_agg = self.aggregate_orders_by_category(orders_df)
            self.save_aggregation_results(category_agg, "category_analytics", "overwrite")
            
            logger.info("Daily batch processing completed successfully")
            return True
            
        except Exception as e:
            logger.error(f"Daily batch processing failed: {e}")
            return False
        finally:
            self.spark.stop()


def main():
    """Main entry point for batch processor"""
    
    # Environment variables with defaults
    pg_host = os.getenv("POSTGRES_HOST", "postgres-service")
    pg_port = int(os.getenv("POSTGRES_PORT", "5432"))
    pg_db = os.getenv("POSTGRES_DB", "orders_db")
    pg_user = os.getenv("POSTGRES_USER", "orders_user")
    pg_password = os.getenv("POSTGRES_PASSWORD", "orders_password")
    
    logger.info(f"Connecting to PostgreSQL at {pg_host}:{pg_port}/{pg_db}")
    
    processor = BatchProcessor(pg_host, pg_port, pg_db, pg_user, pg_password)
    success = processor.run_daily_batch()
    
    sys.exit(0 if success else 1)


if __name__ == "__main__":
    main()
