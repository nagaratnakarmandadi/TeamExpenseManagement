package com.vcube.teamexpensemanager.serviceImpl;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vcube.teamexpensemanager.dto.UserProfileRequest;
import com.vcube.teamexpensemanager.dto.UserRequest;
import com.vcube.teamexpensemanager.entity.Role;
import com.vcube.teamexpensemanager.entity.User;
import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.exceptions.ResourceNotFoundException;
import com.vcube.teamexpensemanager.repository.UserRepository;
import com.vcube.teamexpensemanager.service.UserService;

@Service
@Transactional
public class UserServiceImpl implements UserService {

	private static final Pattern UPI_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]+@[a-zA-Z0-9.-]+$");

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Override
	public User createUser(UserRequest request) {
		if (userRepository.findByEmail(request.email()).isPresent()) {
			throw new BadRequestException("Email already Exist : " + request.email());
		}

		User user = new User();
		user.setEmail(request.email().trim().toLowerCase());
		user.setName(request.name().trim());
		user.setPassword(passwordEncoder.encode("password123"));
		user.setRole(Role.MEMBER);

		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
			userRepository.findByEmail(auth.getName())
					.ifPresent(caller -> user.setOrganization(caller.getOrganization()));
		}

		return userRepository.save(user);
	}

	@Override
	@Transactional(readOnly = true)
	public List<User> getAllUsers() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
			User caller = userRepository.findByEmail(auth.getName()).orElse(null);
			if (caller != null && caller.getOrganization() != null) {
				return userRepository.findByOrganizationId(caller.getOrganization().getId());
			}
		}
		return userRepository.findAll();
	}

	@Override
	@Transactional(readOnly = true)
	public User getUserById(Long id) {
		return userRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("user with ID : " + id + "Not found"));
	}

	@Override
	public User updateProfile(Long id, UserProfileRequest request) {
		User user = getUserById(id);
		user.setName(request.name().trim());

		if (request.upiId() != null && !request.upiId().isBlank()) {
			String normalizedUpi = request.upiId().trim();
			if (!UPI_PATTERN.matcher(normalizedUpi).matches()) {
				throw new BadRequestException("Invalid UPI ID format (expected e.g. name@okaxis)");
			}
			user.setUpiId(normalizedUpi);
		} else {
			user.setUpiId(null);
		}

		user.setDepartment(request.department() != null && !request.department().isBlank() ? request.department().trim() : null);
		user.setPhone(request.phone() != null && !request.phone().isBlank() ? request.phone().trim() : null);

		return userRepository.save(user);
	}

	@Override
	public void deleteUser(Long id) {
		User user = getUserById(id);
		userRepository.delete(user);
	}

}
