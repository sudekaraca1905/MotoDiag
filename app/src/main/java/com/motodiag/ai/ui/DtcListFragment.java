package com.motodiag.ai.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.data.MockDtcRepository;
import com.motodiag.ai.databinding.FragmentDtcListBinding;
import com.motodiag.ai.model.DtcCode;

import java.util.ArrayList;
import java.util.List;

public class DtcListFragment extends Fragment {

    private FragmentDtcListBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDtcListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        bindList();
        binding.btnReread.setOnClickListener(v -> {
            Session.get().setLastDtcs(MockDtcRepository.sampleCodes());
            bindList();
        });
    }

    private void bindList() {
        List<DtcCode> codes = Session.get().getLastDtcs();
        if (codes.isEmpty()) {
            codes = MockDtcRepository.sampleCodes();
            Session.get().setLastDtcs(codes);
        }
        List<String> rows = new ArrayList<>();
        for (DtcCode c : codes) {
            rows.add(c.getCode() + " — " + c.getShortDescription());
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_1, rows);
        binding.listDtc.setAdapter(adapter);
        binding.txtEmpty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);

        List<DtcCode> finalCodes = codes;
        binding.listDtc.setOnItemClickListener((parent, v, position, id) -> {
            Session.get().setSelectedDtc(finalCodes.get(position));
            Navigation.findNavController(v).navigate(R.id.action_dtc_list_to_detail);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}