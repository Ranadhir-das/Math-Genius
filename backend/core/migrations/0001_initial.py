from django.db import migrations, models


class Migration(migrations.Migration):
    initial = True

    dependencies = []

    operations = [
        migrations.CreateModel(
            name="UsageMetric",
            fields=[
                (
                    "id",
                    models.BigAutoField(
                        auto_created=True,
                        primary_key=True,
                        serialize=False,
                        verbose_name="ID",
                    ),
                ),
                ("created_at", models.DateTimeField(auto_now_add=True, db_index=True)),
                ("request_id", models.CharField(db_index=True, max_length=64)),
                ("endpoint", models.CharField(db_index=True, max_length=64)),
                ("provider", models.CharField(max_length=32)),
                ("model_name", models.CharField(blank=True, default="", max_length=64)),
                ("status_code", models.PositiveSmallIntegerField()),
                ("error_code", models.CharField(blank=True, default="", max_length=64)),
                ("input_tokens", models.PositiveIntegerField(default=0)),
                ("output_tokens", models.PositiveIntegerField(default=0)),
                ("latency_ms", models.PositiveIntegerField(default=0)),
                (
                    "estimated_cost_usd",
                    models.DecimalField(decimal_places=6, default=0, max_digits=10),
                ),
            ],
            options={
                "verbose_name": "AI Usage Metric",
                "verbose_name_plural": "AI Usage Metrics",
                "ordering": ["-created_at"],
            },
        ),
    ]
