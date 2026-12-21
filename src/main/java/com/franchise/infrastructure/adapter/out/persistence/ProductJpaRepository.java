package com.franchise.infrastructure.adapter.out.persistence;

import com.franchise.domain.model.StockLeader;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface ProductJpaRepository extends JpaRepository<ProductEntity, Long> {

    List<ProductEntity> findByBranch_IdOrderByIdAsc(long branchId);

    // A candidate wins if no product in its branch has more stock (or a lower ID at equal stock).
    @Query("""
        select new com.franchise.domain.model.StockLeader(
            b.id, b.name, p.id, p.name, p.stock)
        from ProductEntity p join p.branch b
        where b.franchise.id = :franchiseId
          and not exists (
            select 1 from ProductEntity other
            where other.branch.id = b.id
              and (other.stock > p.stock or (other.stock = p.stock and other.id < p.id))
          )
        order by b.id
        """)
    List<StockLeader> findStockLeaders(@Param("franchiseId") long franchiseId);
}
