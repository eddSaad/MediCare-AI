package com.medicare.backend.service.impl;

import com.medicare.backend.dto.assessment.AssessmentPrefillResponse;
import com.medicare.backend.dto.assessment.AssessmentRequest;
import com.medicare.backend.dto.assessment.AssessmentResponse;
import com.medicare.backend.entity.HealthRecord;
import com.medicare.backend.entity.LabTest;
import com.medicare.backend.entity.RiskAssessment;
import com.medicare.backend.entity.User;
import com.medicare.backend.entity.UserProfile;
import com.medicare.backend.entity.enums.LabTestType;
import com.medicare.backend.entity.enums.RiskLabel;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.exception.ErrorResponse;
import com.medicare.backend.exception.ValidationException;
import com.medicare.backend.prediction.PredictionClient;
import com.medicare.backend.prediction.PredictionMapper;
import com.medicare.backend.prediction.PredictionResponse;
import com.medicare.backend.repository.HealthRecordRepository;
import com.medicare.backend.repository.LabTestRepository;
import com.medicare.backend.repository.RiskAssessmentRepository;
import com.medicare.backend.repository.UserProfileRepository;
import com.medicare.backend.security.CurrentUser;
import com.medicare.backend.service.RiskAssessmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class RiskAssessmentServiceImpl implements RiskAssessmentService {

    private final CurrentUser currentUser;
    private final UserProfileRepository profileRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final LabTestRepository labTestRepository;
    private final RiskAssessmentRepository assessmentRepository;
    private final PredictionClient predictionClient;

    @Override
    @Transactional(readOnly = true)
    public AssessmentPrefillResponse getPrefill() {
        Long userId = currentUser.id();
        Optional<UserProfile> profile = profileRepository.findByUserId(userId);
        Optional<HealthRecord> last = healthRecordRepository.findFirstByUserIdOrderByRecordedAtDesc(userId);
        Optional<LabTest> hba1cTest = newerLabTest(userId, LabTestType.HBA1C, last);
        Optional<LabTest> glucoseTest = newerLabTest(userId, LabTestType.FASTING_GLUCOSE, last);

        HealthRecord r = last.orElseGet(HealthRecord::new);
        // Personal data comes from the profile first, then from the last record
        AssessmentRequest values = new AssessmentRequest(
                profile.map(UserProfile::getAge).orElse(r.getAge()),
                profile.map(UserProfile::getGender).orElse(r.getGender()),
                profile.map(UserProfile::getEducationLevel).orElse(r.getEducationLevel()),
                r.getHeightCm(), r.getWeightKg(), r.getWaistCm(), r.getHipCm(),
                r.getToldHighBloodPressure(), r.getToldHighCholesterol(), r.getTakingCholesterolMedication(),
                r.getSleepHours(), r.getEverSmoked(), r.getCurrentSmoking(),
                r.getVigorousActivityFrequency(), r.getVigorousActivityUnit(), r.getVigorousActivityMinutes(),
                hba1cTest.map(LabTest::getValue).orElse(r.getHba1c()),
                glucoseTest.map(LabTest::getValue).orElse(r.getFastingGlucose())
        );
        return new AssessmentPrefillResponse(
                values,
                last.map(HealthRecord::getRecordedAt).orElse(null),
                hba1cTest.map(LabTest::getTakenOn).orElse(null),
                glucoseTest.map(LabTest::getTakenOn).orElse(null)
        );
    }

    @Override
    @Transactional
    public AssessmentResponse assess(AssessmentRequest request) {
        checkConditionalFields(request);
        User user = currentUser.get();
        HealthRecord record = toHealthRecord(request, user);

        // Ask the model first: if it is unavailable nothing is saved and the user can retry
        PredictionResponse prediction = predictionClient.predict(PredictionMapper.toRequest(record));

        healthRecordRepository.save(record);
        RiskAssessment assessment = new RiskAssessment();
        assessment.setUser(user);
        assessment.setHealthRecord(record);
        assessment.setPredictionId(prediction.predictionId());
        assessment.setModelName(prediction.modelName());
        assessment.setModelVersion(prediction.modelVersion());
        assessment.setRiskLabel(RiskLabel.valueOf(prediction.riskLabel().toUpperCase()));
        assessment.setProbability(prediction.probability());
        assessmentRepository.save(assessment);

        fillMissingProfileFields(user.getId(), request);
        return AssessmentResponse.from(assessment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssessmentResponse> getMyAssessments() {
        return assessmentRepository.findByUserIdOrderByCreatedAtDesc(currentUser.id()).stream()
                .map(AssessmentResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AssessmentResponse getMyAssessment(Long id) {
        return assessmentRepository.findByIdAndUserId(id, currentUser.id())
                .map(AssessmentResponse::from)
                .orElseThrow(() -> ApiException.notFound("Assessment not found"));
    }

    /** Skip patterns of the contract: smoking details only for smokers, activity details only when frequency > 0. */
    private void checkConditionalFields(AssessmentRequest request) {
        List<ErrorResponse.Detail> errors = new ArrayList<>();
        if (request.everSmoked() && request.currentSmoking() == null) {
            errors.add(new ErrorResponse.Detail("currentSmoking", "required_if_ever_smoked", "currentSmoking is required when everSmoked is true"));
        }
        if (request.vigorousActivityFrequency() > 0) {
            if (request.vigorousActivityUnit() == null) {
                errors.add(new ErrorResponse.Detail("vigorousActivityUnit", "required_if_frequency", "vigorousActivityUnit is required when frequency > 0"));
            }
            if (request.vigorousActivityMinutes() == null) {
                errors.add(new ErrorResponse.Detail("vigorousActivityMinutes", "required_if_frequency", "vigorousActivityMinutes is required when frequency > 0"));
            }
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    // Fields that do not apply are dropped, so the model never receives them
    private HealthRecord toHealthRecord(AssessmentRequest request, User user) {
        boolean active = request.vigorousActivityFrequency() > 0;
        HealthRecord record = new HealthRecord();
        record.setUser(user);
        record.setAge(request.age());
        record.setGender(request.gender());
        record.setEducationLevel(request.educationLevel());
        record.setHeightCm(request.heightCm());
        record.setWeightKg(request.weightKg());
        record.setWaistCm(request.waistCm());
        record.setHipCm(request.hipCm());
        record.setToldHighBloodPressure(request.toldHighBloodPressure());
        record.setToldHighCholesterol(request.toldHighCholesterol());
        record.setTakingCholesterolMedication(request.takingCholesterolMedication());
        record.setSleepHours(request.sleepHours());
        record.setEverSmoked(request.everSmoked());
        record.setCurrentSmoking(request.everSmoked() ? request.currentSmoking() : null);
        record.setVigorousActivityFrequency(request.vigorousActivityFrequency());
        record.setVigorousActivityUnit(active ? request.vigorousActivityUnit() : null);
        record.setVigorousActivityMinutes(active ? request.vigorousActivityMinutes() : null);
        record.setHba1c(request.hba1c());
        record.setFastingGlucose(request.fastingGlucose());
        return record;
    }

    // Gender and education entered in the form complete an empty profile ("filled once, reused")
    private void fillMissingProfileFields(Long userId, AssessmentRequest request) {
        profileRepository.findByUserId(userId).ifPresent(profile -> {
            if (profile.getGender() == null) profile.setGender(request.gender());
            if (profile.getEducationLevel() == null) profile.setEducationLevel(request.educationLevel());
        });
    }

    // A lab test is used for prefill only if it is at least as recent as the last record
    private Optional<LabTest> newerLabTest(Long userId, LabTestType type, Optional<HealthRecord> last) {
        Optional<LocalDate> recordDay = last.map(r -> LocalDate.ofInstant(r.getRecordedAt(), ZoneId.systemDefault()));
        return labTestRepository.findFirstByUserIdAndTypeOrderByTakenOnDescCreatedAtDesc(userId, type)
                .filter(test -> recordDay.isEmpty() || !test.getTakenOn().isBefore(recordDay.get()));
    }
}
