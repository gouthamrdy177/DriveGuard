from __future__ import annotations

from sqlalchemy import String, event
from sqlalchemy.orm import Mapped, ORMExecuteState, Session, declared_attr, mapped_column, with_loader_criteria


class TenantScoped:
    @declared_attr
    def tenant_id(cls) -> Mapped[str]:
        return mapped_column(String(128), default="default")


@event.listens_for(Session, "do_orm_execute")
def _apply_tenant_filter(execute_state: ORMExecuteState) -> None:
    if not execute_state.is_select:
        return
    tenant_id = execute_state.session.info.get("tenant_id")
    if tenant_id is None:
        return
    execute_state.statement = execute_state.statement.options(
        with_loader_criteria(
            TenantScoped,
            lambda model: model.tenant_id == tenant_id,
            include_aliases=True,
        )
    )


@event.listens_for(Session, "before_flush")
def _enforce_tenant_on_flush(session: Session, _: object, __: object) -> None:
    tenant_id = session.info.get("tenant_id")
    if tenant_id is None:
        return

    for instance in session.new:
        if isinstance(instance, TenantScoped):
            instance.tenant_id = tenant_id
