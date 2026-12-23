package com.icppfit.backend.program;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProgramRepository extends JpaRepository<Program, Long> {
    boolean existsByTitle(String title);
    boolean existsByTitleAndIdNot(String title, Long id);

    /** 쉼표로 이어진 태그 묶음들. Tags.vocabulary로 나눠 쓴다. */
    @Query("select distinct p.tags from Program p where p.tags is not null")
    List<String> findTagColumns();
}