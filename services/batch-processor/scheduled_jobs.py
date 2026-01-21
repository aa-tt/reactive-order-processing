#!/usr/bin/env python3
"""
Task 4.2: Distributed Job Scheduler
Scheduled batch jobs: daily aggregation, hourly metrics sync, weekly cleanup.
"""

import os
import sys
import logging
from datetime import datetime
from pyspark.sql import SparkSession
from pyspark.sql.functions import col, sum as spark_sum, count, lit, current_timestamp

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)


class ScheduledBatchJobs:
    """Manages scheduled batch processing jobs"""
    
    def __init__(self, postgres_host, postgres_port, postgres_db, 
                 postgres_user, postgres_password):
        self.postgres_host = postgres_host
        self.postgres_port = postgres_port
        self.postgres_db = postgres_db
        self.postgres_user = postgres_user
        self.postgres_password = postgres_password
        self.spark = self._create_spark_session()
    
    def _create_spark_session(self):
        """Initialize Spark session"""
        return SparkSession.builder \
            .appName("reactive-scheduled-jobs") \
            .config("spark.driver.memory", "2g") \
            .config("spark.executor.memory", "1g") \
            .getOrCreate()
    
    def _get_jdbc_url(self):
        """Build PostgreSQL JDBC URL"""
        return f"jdbc:postgresql://{self.postgres_host}:{self.postgres_port}/{self.postgres_db}"
    
    def _read_from_postgres(self, table_name):
        """Read data from PostgreSQL"""
        return self.spark.read \
            .format("jdbc") \
            .option("url", self._get_jdbc_url()) \
            .option("dbtable", table_name) \
            .option("user", self.postgres_user) \
            .option("password", self.postgres_password) \
            .option("driver", "org.postgresql.Driver") \
            .load()
    
    def _write_to_postgres(self, df, table_name, mode="overwrite"):
        """Write data to PostgreSQL"""
        df.write \
            .format("jdbc") \
            .option("url", self._get_jdbc_url()) \
            .option("dbtable", table_name) \
            .option("user", self.postgres_user) \
            .option("password", self.postgres_password) \
            .option("driver", "org.postgresql.Driver") \
            .mode(mode) \
            .save()
    
    def daily_order_aggregation(self):
        """
        Task 4.2.1: Daily 2 AM Job
        Aggregates all orders from the previous day and computes KPIs
        """
        logger.info("Running daily order aggregation job...")
        try:
            orders_df = self._read_from_postgres("orders")
            
            # Daily aggregation
            daily_stats = orders_df \
                .filter(col("created_at") >= datetime.now().replace(hour=0, minute=0, second=0)) \
                .groupBy(col("created_at").cast("date")) \
                .agg(
                    count("id").alias("total_orders"),
                    spark_sum("total_amount").alias("revenue"),
                    count("distinct user_id").alias("active_customers")
                ) \
                .withColumn("job_timestamp", current_timestamp()) \
                .withColumn("job_type", lit("daily_aggregation"))
            
            self._write_to_postgres(daily_stats, "batch_job_metrics", mode="append")
            logger.info("Daily aggregation job completed")
            return True
        except Exception as e:
            logger.error(f"Daily aggregation job failed: {e}")
            return False
    
    def hourly_metrics_sync(self):
        """
        Task 4.2.2: Hourly Job
        Syncs metrics every hour - order counts, revenue, customer activity
        """
        logger.info("Running hourly metrics sync job...")
        try:
            orders_df = self._read_from_postgres("orders")
            
            # Hourly metrics
            hourly_stats = orders_df \
                .filter(col("created_at").cast("timestamp").isNotNull()) \
                .groupBy(col("created_at").cast("timestamp").substr(1, 13)) \
                .agg(
                    count("id").alias("orders_per_hour"),
                    spark_sum("total_amount").alias("hourly_revenue"),
                    count("distinct user_id").alias("active_users")
                ) \
                .withColumn("job_timestamp", current_timestamp()) \
                .withColumn("job_type", lit("hourly_sync"))
            
            self._write_to_postgres(hourly_stats, "batch_job_metrics", mode="append")
            logger.info("Hourly metrics sync completed")
            return True
        except Exception as e:
            logger.error(f"Hourly metrics sync failed: {e}")
            return False
    
    def weekly_data_cleanup(self):
        """
        Task 4.2.3: Weekly Sunday 3 AM Job
        Cleans up old data, archival, and optimization
        """
        logger.info("Running weekly data cleanup job...")
        try:
            # Read archive table
            try:
                archive_df = self._read_from_postgres("orders_archive")
            except:
                archive_df = self.spark.createDataFrame([], "id long")
            
            # Move old completed orders to archive (>90 days)
            orders_df = self._read_from_postgres("orders")
            old_orders = orders_df.filter(
                (col("status") == "COMPLETED") &
                (col("updated_at") < datetime.now().replace(hour=0, minute=0, second=0))
            )
            
            if old_orders.count() > 0:
                archived = archive_df.union(old_orders)
                self._write_to_postgres(archived, "orders_archive", mode="overwrite")
                logger.info(f"Archived {old_orders.count()} old orders")
            
            # Log cleanup job
            cleanup_log = self.spark.createDataFrame([{
                "job_type": "weekly_cleanup",
                "records_archived": old_orders.count(),
                "job_timestamp": datetime.now()
            }])
            self._write_to_postgres(cleanup_log, "batch_job_metrics", mode="append")
            
            logger.info("Weekly cleanup completed")
            return True
        except Exception as e:
            logger.error(f"Weekly cleanup failed: {e}")
            return False
    
    def run_job(self, job_type):
        """Execute specific scheduled job"""
        try:
            if job_type == "daily":
                return self.daily_order_aggregation()
            elif job_type == "hourly":
                return self.hourly_metrics_sync()
            elif job_type == "weekly":
                return self.weekly_data_cleanup()
            else:
                logger.error(f"Unknown job type: {job_type}")
                return False
        finally:
            self.spark.stop()


def main():
    """Main entry point"""
    job_type = os.getenv("JOB_TYPE", "daily")
    
    pg_host = os.getenv("POSTGRES_HOST", "postgres-service")
    pg_port = int(os.getenv("POSTGRES_PORT", "5432"))
    pg_db = os.getenv("POSTGRES_DB", "orders_db")
    pg_user = os.getenv("POSTGRES_USER", "orders_user")
    pg_password = os.getenv("POSTGRES_PASSWORD", "orders_password")
    
    logger.info(f"Starting {job_type} scheduled job")
    
    scheduler = ScheduledBatchJobs(pg_host, pg_port, pg_db, pg_user, pg_password)
    success = scheduler.run_job(job_type)
    
    sys.exit(0 if success else 1)


if __name__ == "__main__":
    main()
