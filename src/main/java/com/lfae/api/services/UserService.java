package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.MeResponse;
import com.lfae.api.models.entities.User;
import com.lfae.api.repositories.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Reads dashboard users for the API's endpoints; user management joins it in step 6. */
@Service
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * The signed-in user, read from users rather than the session, whose copy only has the id and role.
     * Not found is rare: CurrentUserFilter already turns a deleted user's request into an anonymous one.
     */
    public MeResponse findMe(UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
        return new MeResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole());
    }
}
