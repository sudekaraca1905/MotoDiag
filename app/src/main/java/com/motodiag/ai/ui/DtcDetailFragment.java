package com.motodiag.ai.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.data.MockDtcRepository;
import com.motodiag.ai.databinding.FragmentDtcDetailBinding;
import com.motodiag.ai.model.DtcCode;

public class DtcDetailFragment extends Fragment {

    private FragmentDtcDetailBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDtcDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        DtcCode dtc = Session.get().getSelectedDtc();
        if (dtc == null) {
            binding.txtCode.setText("—");
            binding.txtExplanation.setText(R.string.no_dtc_selected);
        } else {
            binding.txtCode.setText(dtc.getCode());
            binding.txtSeverity.setText(getString(R.string.severity_label, dtc.getSeverity()));
            binding.txtExplanation.setText(MockDtcRepository.explain(dtc.getCode()));
        }
        binding.btnAskAi.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_detail_to_chat));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}