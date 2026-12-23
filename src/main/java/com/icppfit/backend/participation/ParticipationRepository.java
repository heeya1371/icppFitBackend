package com.icppfit.backend.participation;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParticipationRepository extends JpaRepository<Participation, Long> {
    List<Participation> findByUserId(Long userId);
    List<Participation> findByProgramIdOrderById(Long programId);
    boolean existsByProgramId(Long programId);
    boolean existsByUserIdAndProgramId(Long userId, Long programId);
}
