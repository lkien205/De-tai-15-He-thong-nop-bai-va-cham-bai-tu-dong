package com.example.gradingsystem.service;

import com.example.gradingsystem.dto.SimilarityDtos;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@Profile("api")
public class SubmissionSimilarityService {
    private static final double MINIMUM_SIMILARITY = 0.30;

    private final SubmissionRepository submissions;
    private final AssignmentRepository assignments;

    public SubmissionSimilarityService(SubmissionRepository submissions, AssignmentRepository assignments) {
        this.submissions = submissions;
        this.assignments = assignments;
    }

    @Transactional(readOnly = true)
    public List<SimilarityDtos.SimilarityResponse> findSimilarSubmissions(Long assignmentId) {
        if (!assignments.existsById(assignmentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Assignment not found.");
        }
        List<Submission> records = submissions.findByAssignment_IdOrderBySubmittedAtDesc(assignmentId);
        List<SimilarityDtos.SimilarityResponse> matches = new ArrayList<>();
        for (int firstIndex = 0; firstIndex < records.size(); firstIndex++) {
            Submission first = records.get(firstIndex);
            Set<String> firstTokens = tokens(first.getContent());
            for (int secondIndex = firstIndex + 1; secondIndex < records.size(); secondIndex++) {
                Submission second = records.get(secondIndex);
                if (first.getStudent().getId().equals(second.getStudent().getId())) continue;
                double similarity = jaccard(firstTokens, tokens(second.getContent()));
                if (similarity >= MINIMUM_SIMILARITY) {
                    matches.add(new SimilarityDtos.SimilarityResponse(
                            first.getId(),
                            first.getStudent().getId(),
                            first.getStudent().getName(),
                            second.getId(),
                            second.getStudent().getId(),
                            second.getStudent().getName(),
                            Math.round(similarity * 1000.0) / 10.0
                    ));
                }
            }
        }
        return matches;
    }

    private Set<String> tokens(String content) {
        Set<String> result = new HashSet<>();
        for (String token : content.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (token.length() >= 3) result.add(token);
        }
        return result;
    }

    private double jaccard(Set<String> first, Set<String> second) {
        if (first.isEmpty() || second.isEmpty()) return 0;
        Set<String> intersection = new HashSet<>(first);
        intersection.retainAll(second);
        Set<String> union = new HashSet<>(first);
        union.addAll(second);
        return (double) intersection.size() / union.size();
    }
}
