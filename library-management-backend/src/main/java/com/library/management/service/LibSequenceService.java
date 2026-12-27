package com.library.management.service;

import com.library.management.entity.LibSequence;
import com.library.management.repository.LibSequenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LibSequenceService {
    private final LibSequenceRepository sequenceRepository;

    public LibSequenceService(LibSequenceRepository sequenceRepository) {
        this.sequenceRepository = sequenceRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public long nextValue(String seqKey) {
        LibSequence seq = sequenceRepository.findForUpdate(seqKey).orElse(null);
        if (seq == null) {
            seq = new LibSequence();
            seq.setSeqKey(seqKey);
            seq.setNextValue(2L);
            sequenceRepository.save(seq);
            return 1L;
        }
        long current = seq.getNextValue();
        seq.setNextValue(current + 1L);
        sequenceRepository.save(seq);
        return current;
    }

    public String nextFormatted(String seqKey, String prefix, int padDigits) {
        long val = nextValue(seqKey);
        return prefix + String.format("%0" + padDigits + "d", val);
    }
}
