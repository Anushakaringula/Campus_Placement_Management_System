package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.ResultCorrection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResultCorrectionRepository
        extends JpaRepository<ResultCorrection, Long> {

    List<ResultCorrection> findAllByResult_Round_IdOrderById(Long roundId);
}
