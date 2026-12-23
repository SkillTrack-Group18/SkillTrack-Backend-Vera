package SkillTrack.user;

import SkillTrack.common.BadRequestException;
import SkillTrack.common.CurrentUserProvider;
import SkillTrack.common.ResourceNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.Locale;

/** Creates accounts, and lets the current user see and change their OWN profile. */
@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final CurrentUserProvider currentUserProvider;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, CurrentUserProvider currentUserProvider,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.currentUserProvider = currentUserProvider;
        this.passwordEncoder = passwordEncoder;
    }

    /** Emails are saved and looked up in lower case, so Ama@x.com and ama@x.com are one account. */
    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** New accounts always get the role USER: the client cannot choose a role. */
    @Transactional
    public UserResponse createUser(String fullName, String email, String password, String timezone) {
        String normalizedEmail = normalizeEmail(email);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyUsedException();
        }

        User user = new User();
        user.setFullName(fullName.trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(password));
        if (timezone != null) {
            checkTimezone(timezone);
            user.setTimezone(timezone);
        }
        return UserResponse.from(userRepository.save(user));
    }

    public UserResponse getMe() {
        return UserResponse.from(findMe());
    }

    @Transactional
    public UserResponse updateMe(UpdateProfileRequest request) {
        User user = findMe();
        user.setFullName(request.fullName().trim());
        user.setBio(request.bio());
        user.setAvatarUrl(request.avatarUrl());
        if (request.timezone() != null) {
            checkTimezone(request.timezone());
            user.setTimezone(request.timezone());
        }
        if (request.dailyStudyGoalMinutes() != null) {
            user.setDailyStudyGoalMinutes(request.dailyStudyGoalMinutes());
        }
        return UserResponse.from(userRepository.saveAndFlush(user));   // flush: read back updatedAt
    }

    @Transactional
    public void changeMyPassword(ChangePasswordRequest request) {
        User user = findMe();
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is not correct");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    }

    private User findMe() {
        return userRepository.findById(currentUserProvider.getCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    /** Java (used by the reminders) AND PostgreSQL (used by the views) must both know the name. */
    private void checkTimezone(String timezone) {
        if (!ZoneId.getAvailableZoneIds().contains(timezone) || !userRepository.databaseKnowsTimezone(timezone)) {
            throw new BadRequestException("Unknown time zone. Use a name like Africa/Accra");
        }
    }
}
