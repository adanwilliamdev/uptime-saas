"""adiciona detecção real de offline e notificações de incidentes

Revision ID: 8f1a2c3d4e5f
Revises: 4ab2704b84d0
Create Date: 2026-09-27 19:21:00.000000
"""
from alembic import op
import sqlalchemy as sa


revision = '8f1a2c3d4e5f'
down_revision = '4ab2704b84d0'
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.add_column('monitors', sa.Column('failure_threshold', sa.Integer(), nullable=False, server_default='2'))
    op.add_column('monitors', sa.Column('consecutive_failures', sa.Integer(), nullable=False, server_default='0'))
    op.add_column('monitors', sa.Column('consecutive_successes', sa.Integer(), nullable=False, server_default='0'))
    op.add_column('monitors', sa.Column('last_status', sa.Boolean(), nullable=True))
    op.add_column('monitors', sa.Column('last_checked_at', sa.DateTime(timezone=True), nullable=True))
    op.add_column('monitors', sa.Column('notify_webhook_url', sa.String(length=500), nullable=True))
    op.add_column('monitors', sa.Column('notify_email', sa.String(length=255), nullable=True))
    op.add_column('incidents', sa.Column('notified', sa.Boolean(), nullable=False, server_default='false'))

    # Remove os server_default depois do backfill: novas linhas passam a usar
    # o default do lado da aplicação (SQLAlchemy), mantendo o schema limpo.
    op.alter_column('monitors', 'failure_threshold', server_default=None)
    op.alter_column('monitors', 'consecutive_failures', server_default=None)
    op.alter_column('monitors', 'consecutive_successes', server_default=None)
    op.alter_column('incidents', 'notified', server_default=None)


def downgrade() -> None:
    op.drop_column('incidents', 'notified')
    op.drop_column('monitors', 'notify_email')
    op.drop_column('monitors', 'notify_webhook_url')
    op.drop_column('monitors', 'last_checked_at')
    op.drop_column('monitors', 'last_status')
    op.drop_column('monitors', 'consecutive_successes')
    op.drop_column('monitors', 'consecutive_failures')
    op.drop_column('monitors', 'failure_threshold')
